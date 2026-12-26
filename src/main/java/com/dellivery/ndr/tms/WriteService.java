package com.dellivery.ndr.tms;

import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** The only way to write to the TMS: one action of each kind per NDR, recorded before it is sent. */
@Service
public class WriteService {
    /** DONE: the TMS has it. PENDING: unknown, call again later. CONFLICT: a different write exists. */
    public enum Result { DONE, PENDING, REJECTED, CONFLICT }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final JdbcClient jdbc;

    public WriteService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** action is one of reattempt, address, payment-mode, rto, opt-out. */
    public Result write(TmsClient tms, String awb, String ndrId, String action, Map<String, Object> payload) {
        String json = JSON.writeValueAsString(new TreeMap<>(payload)); // stable field order
        String key = Keys.idempotencyKey(tms.tenantRef(), awb, ndrId, action, json);

        jdbc.sql("""
                insert into write_log (idempotency_key, tenant_ref, awb, ndr_id, action, payload, status)
                values (?, ?, ?, ?, ?, ?::jsonb, 'PENDING')
                on conflict do nothing
                """).params(key, tms.tenantRef(), awb, ndrId, action, json).update();

        String status = jdbc.sql("select status from write_log where idempotency_key = ?")
                .param(key).query(String.class).optional().orElse(null);
        if (status == null) return Result.CONFLICT; // blocked by the unique index
        if (status.equals("DONE")) return Result.DONE;
        if (status.equals("FAILED")) return Result.REJECTED;

        jdbc.sql("update write_log set attempts = attempts + 1 where idempotency_key = ?").param(key).update();
        try {
            tms.write(awb, action, json, key);
        } catch (TmsException e) {
            if (e.retryable()) return Result.PENDING;
            setStatus(key, "FAILED");
            return Result.REJECTED;
        }
        setStatus(key, "DONE");
        return Result.DONE;
    }

    private void setStatus(String key, String status) {
        jdbc.sql("update write_log set status = ? where idempotency_key = ?").params(status, key).update();
    }
}
