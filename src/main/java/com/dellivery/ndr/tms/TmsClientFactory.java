package com.dellivery.ndr.tms;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The limit is per key, so each key gets one client and one limiter. */
@Component
public class TmsClientFactory {
    private final Map<String, TmsClient> clients = new ConcurrentHashMap<>();
    private final String baseUrl;
    private final int requestsPerMinute;

    @Value("${app.tms.api-key:}")
    private String configuredKey;

    public TmsClientFactory(@Value("${app.tms.base-url}") String baseUrl,
                            @Value("${app.tms.requests-per-minute}") int requestsPerMinute) {
        this.baseUrl = baseUrl;
        this.requestsPerMinute = requestsPerMinute;
    }

    /** Finds a client after a restart. Only the configured key survives; others return once used again. */
    public Optional<TmsClient> byRef(String tenantRef) {
        if (configuredKey != null && !configuredKey.isBlank() && Keys.tenantRef(configuredKey).equals(tenantRef)) {
            return Optional.of(forKey(configuredKey));
        }
        return Optional.ofNullable(clients.get(tenantRef));
    }

    public TmsClient forKey(String apiKey) {
        String ref = Keys.tenantRef(apiKey);
        return clients.computeIfAbsent(ref,
                r -> new TmsClient(new TmsHttp(baseUrl, apiKey, new RateLimiter(requestsPerMinute)), r));
    }
}
