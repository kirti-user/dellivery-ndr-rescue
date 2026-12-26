package com.dellivery.ndr.tms;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The limit is per key, so each key gets one client and one limiter. */
@Component
public class TmsClientFactory {
    private final Map<String, TmsClient> clients = new ConcurrentHashMap<>();
    private final String baseUrl;
    private final int requestsPerMinute;

    public TmsClientFactory(@Value("${app.tms.base-url}") String baseUrl,
                            @Value("${app.tms.requests-per-minute}") int requestsPerMinute) {
        this.baseUrl = baseUrl;
        this.requestsPerMinute = requestsPerMinute;
    }

    public TmsClient forKey(String apiKey) {
        String ref = Keys.tenantRef(apiKey);
        return clients.computeIfAbsent(ref,
                r -> new TmsClient(new TmsHttp(baseUrl, apiKey, new RateLimiter(requestsPerMinute)), r));
    }
}
