package com.dellivery.ndr.tms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Needs the database. The fake TMS fails five times, then accepts the write. */
@SpringBootTest
class WriteRetryTest {
    private static final List<String> SENT = new CopyOnWriteArrayList<>();
    private static HttpServer server;

    @DynamicPropertySource
    static void fakeTms(DynamicPropertyRegistry registry) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes());
            SENT.add(exchange.getRequestHeaders().getFirst("Idempotency-Key") + " " + body);
            exchange.sendResponseHeaders(SENT.size() <= 5 ? 500 : 200, -1);
            exchange.close();
        });
        server.start();
        registry.add("app.tms.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stop() { server.stop(0); }

    @Autowired WriteService writes;
    @Autowired TmsClientFactory factory;

    @Test
    void pendingWriteIsRetriedWithTheSameKeyAndBody() {
        TmsClient tms = factory.forKey("test-" + UUID.randomUUID());
        Map<String, Object> payload = Map.of("slot", "evening", "date", "2026-12-28", "note", "test");

        assertEquals(WriteService.Result.PENDING, writes.write(tms, "T1", "N1", "reattempt", payload));
        String key = SENT.get(0).split(" ")[0];
        assertEquals(WriteService.Result.DONE, writes.retry(tms, key));
        assertEquals(WriteService.Result.DONE, writes.write(tms, "T1", "N1", "reattempt", payload));

        assertEquals(6, SENT.size()); // five failures, one success, nothing after DONE
        assertEquals(1, SENT.stream().distinct().count());
    }

    @Test
    void aSecondDifferentRescheduleIsBlocked() {
        TmsClient tms = factory.forKey("test-" + UUID.randomUUID());
        writes.write(tms, "T2", "N2", "reattempt", Map.of("date", "2026-12-28", "slot", "evening"));
        assertEquals(WriteService.Result.CONFLICT,
                writes.write(tms, "T2", "N2", "reattempt", Map.of("date", "2026-12-29", "slot", "morning")));
    }
}
