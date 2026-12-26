package com.dellivery.ndr.conversation;

import com.dellivery.ndr.tms.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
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
        return startFromEvent(tms, awb, event);
    }

    /** Also used by the poller, which already has the event and needs no extra TMS call. */
    public synchronized Started startFromEvent(TmsClient tms, String awb, JsonNode event) {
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
        TmsClient tms = clients.computeIfAbsent(id, this::restore);
        if (tms == null) throw new NoSuchElementException("Unknown conversation");
        var row = jdbc.sql("""
                select c.awb, c.ndr_id, c.state, c.human_takeover, c.pending::text as pending, s.city, s.phone_hash
                from conversation c join shipment s using (tenant_ref, awb) where c.id = ?
                """).param(id).query().singleRow();
        String awb = (String) row.get("awb");
        Engine.State before = JSON.readValue((String) row.get("pending"), Engine.State.class);
        say(tms, awb, id, "CUSTOMER", text);

        Engine engine = new Engine(LocalDate.now(ZoneId.of("Asia/Kolkata")), pin -> serviceable(tms, pin));
        Engine.Turn turn = engine.handle(before, text);
        // during takeover the agent stays silent, but STOP is always honoured
        if ((Boolean) row.get("human_takeover") && !"opt-out".equals(turn.write())) return List.of();
        String reply = turn.reply();
        String current = (String) row.get("state");
        // a chat message must not overwrite "write still pending" or "desk needed"
        boolean waiting = current.equals("WRITING") || current.equals("NEEDS_AGENT");
        String dbState = waiting && turn.write() == null ? current : turn.state().phase();

        if (turn.write() != null) {
            Map<String, Object> payload = new HashMap<>(turn.state().data());
            if (turn.write().equals("address")) payload.put("city", row.get("city"));
            if (turn.write().equals("opt-out")) {
                // recorded locally first: we stay silent even if the TMS call fails
                jdbc.sql("insert into opt_out (phone_hash) values (?) on conflict do nothing")
                        .param(row.get("phone_hash")).update();
            }
            timeline(tms, awb, "WRITE_REQUESTED", Map.of("action", turn.write()));
            var result = writes.write(tms, awb, (String) row.get("ndr_id"), turn.write(), payload);
            timeline(tms, awb, "WRITE_" + result, Map.of("action", turn.write()));
            if (!turn.write().equals("opt-out")) {
                reply = Messages.get(turn.state().lang(), result == WriteService.Result.DONE ? "done" : "noted");
                if (result == WriteService.Result.PENDING) dbState = "WRITING";
                else if (result != WriteService.Result.DONE) dbState = "NEEDS_AGENT";
            }
        }

        jdbc.sql("""
                update conversation set state = ?, language = ?, pending = ?::jsonb, outcome = coalesce(?, outcome),
                    resolved_at = case when ? = 'RESOLVED' then now() else resolved_at end
                where id = ?
                """).params(dbState, turn.state().lang(), JSON.writeValueAsString(turn.state()), turn.write(), dbState, id).update();

        if (!dbState.equals(current)) timeline(tms, awb, "STATE_" + dbState, Map.of());

        if (reply == null) return List.of();
        say(tms, awb, id, "AGENT", reply);
        return List.of(reply);
    }

    /** Retries writes whose outcome is unknown. Stops after 20 attempts and asks the desk. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public synchronized void retryPendingWrites() {
        var due = jdbc.sql("""
                select idempotency_key, tenant_ref, awb, ndr_id, action, attempts from write_log
                where status = 'PENDING' and attempts < 20 and last_attempt_at < now() - interval '1 minute'
                order by last_attempt_at limit 20
                """).query().listOfRows();
        for (var row : due) {
            var client = factory.byRef((String) row.get("tenant_ref"));
            if (client.isEmpty()) continue;
            var result = writes.retry(client.get(), (String) row.get("idempotency_key"));
            settle(client.get(), row, result);
        }
    }

    private void settle(TmsClient tms, Map<String, Object> write, WriteService.Result result) {
        String awb = (String) write.get("awb");
        String action = (String) write.get("action");
        timeline(tms, awb, "RETRY_" + result, Map.of("action", action));
        boolean gaveUp = result == WriteService.Result.PENDING && (Integer) write.get("attempts") + 1 >= 20;
        if (action.equals("opt-out") || (result == WriteService.Result.PENDING && !gaveUp)) return;

        String state = result == WriteService.Result.DONE ? "RESOLVED" : "NEEDS_AGENT";
        var moved = jdbc.sql("""
                update conversation set state = ?, outcome = ?,
                    resolved_at = case when ? = 'RESOLVED' then now() else resolved_at end
                where tenant_ref = ? and ndr_id = ? and state in ('WRITING','CONFIRMING')
                returning id, language
                """).params(state, action, state, tms.tenantRef(), write.get("ndr_id")).query().listOfRows();
        for (var conversation : moved) {
            timeline(tms, awb, "STATE_" + state, Map.of());
            boolean takenOver = jdbc.sql("select human_takeover from conversation where id = ?")
                    .param(conversation.get("id")).query(Boolean.class).single();
            if (state.equals("RESOLVED") && !takenOver) {
                say(tms, awb, (UUID) conversation.get("id"), "AGENT",
                        Messages.get((String) conversation.get("language"), "done"));
            }
        }
    }

    private TmsClient restore(UUID id) {
        return jdbc.sql("select tenant_ref from conversation where id = ?").param(id).query(String.class)
                .optional().flatMap(factory::byRef).orElse(null);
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
