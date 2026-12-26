package com.dellivery.ndr.conversation;

import com.dellivery.ndr.tms.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ConversationService {
    public record Started(String conversationId, List<String> messages) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final JdbcClient jdbc;
    private final TmsClientFactory factory;
    private final WriteService writes;
    /** Keys stay in memory only, so conversations must be restarted after a restart. */
    private final Map<UUID, TmsClient> clients = new ConcurrentHashMap<>();

    public ConversationService(JdbcClient jdbc, TmsClientFactory factory, WriteService writes) {
        this.jdbc = jdbc;
        this.factory = factory;
        this.writes = writes;
    }

    public synchronized Started start(String awb, String apiKey) {
        TmsClient tms = factory.forKey(apiKey);
        JsonNode event = find(tms.ndr(awb));
        if (event == null) throw new NoSuchElementException("No NDR for this AWB");

        String ndrId = event.path("ndr_id").asString("");
        String reason = event.path("reason_code").asString("");
        String phoneHash = Keys.tenantRef(event.path("customer").path("phone").asString(""));

        var existing = jdbc.sql("select id from conversation where tenant_ref = ? and ndr_id = ?")
                .params(tms.tenantRef(), ndrId).query(UUID.class).optional();
        if (existing.isPresent()) {
            clients.put(existing.get(), tms);
            var first = jdbc.sql("select body from message where conversation_id = ? order by id limit 1")
                    .param(existing.get()).query(String.class).list();
            return new Started(existing.get().toString(), first);
        }

        jdbc.sql("""
                insert into shipment (tenant_ref, awb, ndr_id, brand, reason_code, attempt_no, attempted_at,
                    payment_mode, customer_name, phone, phone_hash, address_line1, city, pincode)
                values (?, ?, ?, ?, ?, ?, ?::timestamptz, ?, ?, ?, ?, ?, ?, ?)
                on conflict (tenant_ref, awb) do update set ndr_id = excluded.ndr_id, reason_code = excluded.reason_code
                """).params(tms.tenantRef(), awb, ndrId, event.path("brand").asString(""), reason,
                event.path("attempt_no").asInt(1), event.path("attempted_at").asString(""),
                event.path("payment_mode").asString(""), event.path("customer").path("name").asString(""),
                event.path("customer").path("phone").asString(""), phoneHash,
                event.path("address").path("line1").asString(""), event.path("address").path("city").asString(""),
                event.path("address").path("pincode").asString("")).update();

        boolean optedOut = jdbc.sql("select count(*) from opt_out where phone_hash = ?")
                .param(phoneHash).query(Integer.class).single() > 0;
        UUID id = UUID.randomUUID();
        String lang = Messages.supported(event.path("customer").path("preferred_language").asString(""));
        Engine.State state = optedOut
                ? new Engine.State("OPTED_OUT", reason, null, Map.of(), lang)
                : Engine.State.start(reason, lang);
        jdbc.sql("""
                insert into conversation (id, tenant_ref, awb, ndr_id, state, language, pending)
                values (?, ?, ?, ?, ?, ?, ?::jsonb)
                """).params(id, tms.tenantRef(), awb, ndrId, state.phase(), lang, JSON.writeValueAsString(state)).update();
        clients.put(id, tms);
        timeline(tms, awb, "NDR_RECEIVED", Map.of("reason", reason));
        if (optedOut) return new Started(id.toString(), List.of());

        String hello = Engine.opening(reason, event.path("brand").asString("your"), lang);
        say(tms, awb, id, "AGENT", hello);
        return new Started(id.toString(), List.of(hello));
    }

    public synchronized List<String> receive(UUID id, String text) {
        TmsClient tms = clients.get(id);
        if (tms == null) throw new NoSuchElementException("Unknown conversation");
        var row = jdbc.sql("""
                select c.awb, c.ndr_id, c.pending::text as pending, s.city, s.phone_hash
                from conversation c join shipment s using (tenant_ref, awb) where c.id = ?
                """).param(id).query().singleRow();
        String awb = (String) row.get("awb");
        Engine.State before = JSON.readValue((String) row.get("pending"), Engine.State.class);
        say(tms, awb, id, "CUSTOMER", text);

        Engine engine = new Engine(LocalDate.now(ZoneId.of("Asia/Kolkata")), pin -> serviceable(tms, pin));
        Engine.Turn turn = engine.handle(before, text);
        String reply = turn.reply();
        String dbState = turn.state().phase();

        if (turn.write() != null) {
            Map<String, Object> payload = new HashMap<>(turn.state().data());
            if (turn.write().equals("address")) payload.put("city", row.get("city"));
            if (turn.write().equals("opt-out")) {
                // recorded locally first: we stay silent even if the TMS call fails
                jdbc.sql("insert into opt_out (phone_hash) values (?) on conflict do nothing")
                        .param(row.get("phone_hash")).update();
            }
            var result = writes.write(tms, awb, (String) row.get("ndr_id"), turn.write(), payload);
            timeline(tms, awb, "WRITE_" + result, Map.of("action", turn.write()));
            if (!turn.write().equals("opt-out")) {
                reply = Messages.get(turn.state().lang(), result == WriteService.Result.DONE ? "done" : "noted");
                if (result == WriteService.Result.PENDING) dbState = "WRITING";
            }
        }

        jdbc.sql("""
                update conversation set state = ?, language = ?, pending = ?::jsonb, outcome = coalesce(?, outcome),
                    resolved_at = case when ? = 'RESOLVED' then now() else resolved_at end
                where id = ?
                """).params(dbState, turn.state().lang(), JSON.writeValueAsString(turn.state()), turn.write(), dbState, id).update();

        if (reply == null) return List.of();
        say(tms, awb, id, "AGENT", reply);
        return List.of(reply);
    }

    private boolean serviceable(TmsClient tms, String pincode) {
        try {
            return tms.pincode(pincode).path("serviceable").asBoolean(true);
        } catch (TmsException e) {
            if (e.status() == 404 || e.status() == 422) return false;
            throw e;
        }
    }

    private void say(TmsClient tms, String awb, UUID id, String sender, String body) {
        jdbc.sql("insert into message (conversation_id, sender, body) values (?, ?, ?)")
                .params(id, sender, body).update();
        timeline(tms, awb, "MESSAGE_" + sender, Map.of());
    }

    private void timeline(TmsClient tms, String awb, String type, Map<String, String> detail) {
        jdbc.sql("insert into timeline_event (tenant_ref, awb, event_type, detail) values (?, ?, ?, ?::jsonb)")
                .params(tms.tenantRef(), awb, type, JSON.writeValueAsString(detail)).update();
    }

    /** The response shape is not documented: find the first object that has a reason_code. */
    private static JsonNode find(JsonNode node) {
        if (node.has("reason_code")) return node;
        for (JsonNode child : node) {
            JsonNode found = find(child);
            if (found != null) return found;
        }
        return null;
    }
}
