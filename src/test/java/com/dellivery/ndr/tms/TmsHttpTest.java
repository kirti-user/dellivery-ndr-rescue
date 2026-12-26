package com.dellivery.ndr.tms;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A local fake TMS. No database or network access needed. */
class TmsHttpTest {
    private HttpServer server;
    private final List<Integer> script = new ArrayList<>(); // status per call; 0 = drop the response
    private final List<String> keys = new ArrayList<>();
    private final List<Long> waits = new ArrayList<>();
    private int calls;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            keys.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            int status = calls < script.size() ? script.get(calls) : 200;
            calls++;
            if (status != 0) {
                if (status == 429) exchange.getResponseHeaders().add("Retry-After", "7");
                exchange.sendResponseHeaders(status, -1);
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private TmsHttp client() {
        return new TmsHttp("http://127.0.0.1:" + server.getAddress().getPort(), "test",
                new RateLimiter(30), waits::add, Duration.ofSeconds(2));
    }

    @Test
    void retries500AndKeepsTheSameKey() {
        script.addAll(List.of(500, 503));
        client().post("/x", "{}", "k1");
        assertEquals(List.of("k1", "k1", "k1"), keys);
    }

    @Test
    void retriesALostResponseWithTheSameKey() {
        script.add(0);
        client().post("/x", "{}", "k2");
        // The JDK may itself resend a dropped GET, but never a POST.
        assertEquals(List.of("k2", "k2"), keys);
    }

    @Test
    void honoursRetryAfter() {
        script.add(429);
        client().get("/x", false);
        assertTrue(waits.get(0) >= 7000);
    }

    @Test
    void doesNotRetryARejection() {
        script.add(422);
        TmsException e = assertThrows(TmsException.class, () -> client().post("/x", "{}", "k3"));
        assertFalse(e.retryable());
        assertEquals(1, calls);
    }

    @Test
    void givesUpAsUnknownAfterFiveAttempts() {
        script.addAll(List.of(500, 500, 500, 500, 500));
        TmsException e = assertThrows(TmsException.class, () -> client().post("/x", "{}", "k4"));
        assertTrue(e.retryable());
        assertEquals(5, calls);
    }

    @Test
    void neverExceedsTheLimitAndReservesRoomForWrites() throws InterruptedException {
        AtomicLong now = new AtomicLong();
        RateLimiter limiter = new RateLimiter(30, now::get, now::addAndGet);
        for (int i = 0; i < 20; i++) limiter.acquire(true);
        for (int i = 0; i < 10; i++) limiter.acquire(false);
        assertEquals(0, now.get());
        limiter.acquire(false);
        assertEquals(60_000, now.get());
    }

    @Test
    void sameIntentGivesSameIdempotencyKey() {
        assertEquals(Keys.idempotencyKey("t", "a", "n", "rto", "{}"), Keys.idempotencyKey("t", "a", "n", "rto", "{}"));
        assertNotEquals(Keys.idempotencyKey("t", "a", "n", "rto", "{}"), Keys.idempotencyKey("t", "a", "m", "rto", "{}"));
    }
}
