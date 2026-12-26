package com.dellivery.ndr.tms;

import java.util.ArrayDeque;
import java.util.function.LongSupplier;

/** Sliding one-minute window. Polling may use only part of it, so writes are never starved. */
public final class RateLimiter {
    private static final long WINDOW_MS = 60_000;

    public interface Sleeper { void sleep(long millis) throws InterruptedException; }

    private final int limit;
    private final int backgroundLimit;
    private final LongSupplier clockMs;
    private final Sleeper sleeper;
    private final ArrayDeque<Long> sent = new ArrayDeque<>();

    public RateLimiter(int limit) {
        this(limit, () -> System.nanoTime() / 1_000_000, Thread::sleep);
    }

    public RateLimiter(int limit, LongSupplier clockMs, Sleeper sleeper) {
        this.limit = limit;
        this.backgroundLimit = Math.max(1, limit * 2 / 3);
        this.clockMs = clockMs;
        this.sleeper = sleeper;
    }

    public void acquire(boolean background) throws InterruptedException {
        int max = background ? backgroundLimit : limit;
        while (true) {
            long wait;
            synchronized (this) {
                long now = clockMs.getAsLong();
                while (!sent.isEmpty() && now - sent.peekFirst() >= WINDOW_MS) sent.pollFirst();
                if (sent.size() < max) {
                    sent.addLast(now);
                    return;
                }
                // wait until enough old requests leave the window
                long target = sent.stream().skip(sent.size() - max).findFirst().orElseThrow();
                wait = WINDOW_MS - (now - target);
            }
            sleeper.sleep(wait); // outside the lock, so a write can overtake a waiting poll
        }
    }
}
