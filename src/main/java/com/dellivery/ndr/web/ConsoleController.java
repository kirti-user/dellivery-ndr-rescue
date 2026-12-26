package com.dellivery.ndr.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Ops desk API. Closed unless CONSOLE_TOKEN is set and sent as X-Console-Token. */
@RestController
@RequestMapping("/api/console")
public class ConsoleController {
    public record Reply(String text) {}

    private final JdbcClient jdbc;
    private final String token;

    public ConsoleController(JdbcClient jdbc, @Value("${app.console-token:}") String token) {
        this.jdbc = jdbc;
        this.token = token;
    }

    @GetMapping("/conversations")
    public List<Map<String, Object>> list(@RequestHeader(name = "X-Console-Token", required = false) String sent,
                                          @RequestParam(defaultValue = "") String state,
                                          @RequestParam(defaultValue = "") String reason,
                                          @RequestParam(defaultValue = "") String language) {
        check(sent);
        return jdbc.sql("""
                select c.id, c.awb, s.brand, s.reason_code, c.language, c.state, c.outcome,
                       c.human_takeover, c.created_at
                from conversation c join shipment s using (tenant_ref, awb)
                where (:state = '' or c.state = :state)
                  and (:reason = '' or s.reason_code = :reason)
                  and (:language = '' or c.language = :language)
                order by c.created_at desc limit 200
                """).param("state", state).param("reason", reason).param("language", language)
                .query().listOfRows();
    }

    @GetMapping("/conversations/{id}")
    public Map<String, Object> detail(@RequestHeader(name = "X-Console-Token", required = false) String sent,
                                      @PathVariable UUID id) {
        check(sent);
        var messages = jdbc.sql("select sender, body, created_at from message where conversation_id = ? order by id")
                .param(id).query().listOfRows();
        var timeline = jdbc.sql("""
                select t.event_type, t.detail::text as detail, t.created_at
                from timeline_event t join conversation c using (tenant_ref, awb)
                where c.id = ? order by t.id
                """).param(id).query().listOfRows();
        return Map.of("messages", messages, "timeline", timeline);
    }

    @PostMapping("/conversations/{id}/{action}")
    public void act(@RequestHeader(name = "X-Console-Token", required = false) String sent,
                    @PathVariable UUID id, @PathVariable String action,
                    @RequestBody(required = false) Reply reply) {
        check(sent);
        int changed = switch (action) {
            case "takeover" -> update("update conversation set human_takeover = true where id = ?", id);
            case "release" -> update("update conversation set human_takeover = false where id = ?", id);
            case "handled" -> update("""
                    update conversation set state = 'CLOSED', human_takeover = false
                    where id = ? and state <> 'OPTED_OUT'
                    """, id);
            case "reply" -> reply(id, reply);
            default -> 0;
        };
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Not allowed for this conversation");
        jdbc.sql("""
                insert into timeline_event (tenant_ref, awb, event_type)
                select tenant_ref, awb, ? from conversation where id = ?
                """).params("DESK_" + action.toUpperCase(), id).update();
    }

    @GetMapping("/metrics")
    public Map<String, Object> metrics(@RequestHeader(name = "X-Console-Token", required = false) String sent) {
        check(sent);
        return jdbc.sql("""
                select count(*) as total,
                  count(*) filter (where exists (select 1 from message m
                      where m.conversation_id = c.id and m.sender = 'AGENT')) as contacted,
                  count(*) filter (where exists (select 1 from message m
                      where m.conversation_id = c.id and m.sender = 'CUSTOMER')) as replied,
                  count(*) filter (where c.state = 'RESOLVED') as resolved,
                  count(*) filter (where c.state = 'RESOLVED'
                      and c.outcome in ('reattempt','address','payment-mode')) as rescued,
                  count(*) filter (where c.state in ('NEEDS_AGENT','NO_REPLY_HANDOFF')
                      or c.human_takeover) as needs_desk,
                  percentile_cont(0.5) within group (
                      order by (extract(epoch from (c.resolved_at - s.attempted_at)) / 60)::float8
                  ) filter (where c.resolved_at is not null) as median_minutes
                from conversation c join shipment s using (tenant_ref, awb)
                """).query().singleRow();
    }

    private int update(String sql, UUID id) {
        return jdbc.sql(sql).param(id).update();
    }

    /** Desk messages need a takeover first, and never reach an opted-out phone. */
    private int reply(UUID id, Reply reply) {
        if (reply == null || reply.text() == null || reply.text().isBlank()) return 0;
        return jdbc.sql("""
                insert into message (conversation_id, sender, body)
                select c.id, 'OPS', ? from conversation c join shipment s using (tenant_ref, awb)
                where c.id = ? and c.human_takeover and c.state <> 'OPTED_OUT'
                  and not exists (select 1 from opt_out o where o.phone_hash = s.phone_hash)
                """).params(reply.text().trim(), id).update();
    }

    private void check(String sent) {
        if (token.isBlank() || sent == null || !MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }
}
