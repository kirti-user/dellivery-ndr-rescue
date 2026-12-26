package com.dellivery.ndr.tms;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/** Sends one logical request: rate limited, retried, and with the same Idempotency-Key on every attempt. */
public final class TmsHttp {
    private static final int MAX_ATTEMPTS = 5;

    private final String baseUrl;
    private final String apiKey;
    private final RateLimiter limiter;
    private final RateLimiter.Sleeper sleeper;
    private final Duration timeout;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public TmsHttp(String baseUrl, String apiKey, RateLimiter limiter) {
        this(baseUrl, apiKey, limiter, Thread::sleep, Duration.ofSeconds(20));
    }

    TmsHttp(String baseUrl, String apiKey, RateLimiter limiter, RateLimiter.Sleeper sleeper, Duration timeout) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
        this.limiter = limiter;
        this.sleeper = sleeper;
        this.timeout = timeout;
    }

    public String get(String path, boolean background) {
        return send("GET", path, null, null, background);
    }

    public String post(String path, String json, String idempotencyKey) {
        return send("POST", path, json, idempotencyKey, false);
    }

    private String send(String method, String path, String json, String key, boolean background) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(timeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .method(method, json == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json));
        if (key != null) request.header("Idempotency-Key", key);

        int status = 0;
        try {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                limiter.acquire(background);
                long retryAfterMs = 0;
                try {
                    HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
                    status = response.statusCode();
                    if (status < 300) return response.body();
                    if (status != 429 && status < 500) {
                        // Body is left out of the message: it can echo addresses or phone numbers.
                        throw new TmsException(status, false, method + " rejected with " + status);
                    }
                    retryAfterMs = response.headers().firstValueAsLong("Retry-After").orElse(0) * 1000;
                } catch (IOException lostOrTimedOut) {
                    status = 0;
                }
                if (attempt < MAX_ATTEMPTS) {
                    long backoff = (500L << (attempt - 1)) + ThreadLocalRandom.current().nextLong(250);
                    sleeper.sleep(Math.max(backoff, retryAfterMs));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TmsException(status, true, "Interrupted");
        }
        throw new TmsException(status, true, method + " failed after " + MAX_ATTEMPTS + " attempts");
    }
}
