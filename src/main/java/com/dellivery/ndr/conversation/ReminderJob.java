package com.dellivery.ndr.conversation;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** One reminder after silence, then hand the conversation to the desk. */
@Component
public class ReminderJob {
    private static final String SILENT = """
            state in ('AWAITING_REPLY','COLLECTING','CONFIRMING') and not human_takeover
            and (select max(m.created_at) from message m where m.conversation_id = c.id)
                < now() - make_interval(mins => ?)
            """;

    private final JdbcClient jdbc;
    private final int minutes;

    public ReminderJob(JdbcClient jdbc, @Value("${app.reminder-minutes:60}") int minutes) {
        this.jdbc = jdbc;
        this.minutes = minutes;
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void run() {
        // handover first, so a conversation is never reminded and handed over in the same run
        jdbc.sql("""
                with moved as (
                    update conversation c set state = 'NO_REPLY_HANDOFF'
                    where reminder_sent_at is not null and %s returning tenant_ref, awb)
                insert into timeline_event (tenant_ref, awb, event_type)
                select tenant_ref, awb, 'STATE_NO_REPLY_HANDOFF' from moved
                """.formatted(SILENT)).param(minutes).update();

        var due = jdbc.sql("select id, language from conversation c where reminder_sent_at is null and " + SILENT)
                .param(minutes).query().listOfRows();
        for (var row : due) {
            UUID id = (UUID) row.get("id");
            jdbc.sql("insert into message (conversation_id, sender, body) values (?, 'AGENT', ?)")
                    .params(id, Messages.get((String) row.get("language"), "reminder")).update();
            jdbc.sql("update conversation set reminder_sent_at = now() where id = ?").param(id).update();
            jdbc.sql("""
                    insert into timeline_event (tenant_ref, awb, event_type)
                    select tenant_ref, awb, 'REMINDER_SENT' from conversation where id = ?
                    """).param(id).update();
        }
    }
}
