package io.github.luisfcalmeida.adoptionplatform.config;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Token-bucket rate limiter, one bucket per client key (the client IP).
 * <p>
 * Each bucket holds up to {@code requests} tokens and refills continuously, so a client can make {@code requests}
 * requests per {@code window} on average, with bursts up to that number. Kept in memory: there is one app instance.
 * To bound memory, buckets that are full again (idle clients) are dropped once more than
 * {@link #MAX_TRACKED_CLIENTS} clients are tracked.
 */
final class RateLimiter {

    static final int MAX_TRACKED_CLIENTS = 10_000;
    private static final long CLEANUP_INTERVAL_NANOS = Duration.ofSeconds(1).toNanos();

    /** Whether the request may go ahead; if not, how long to wait and whether this is the first refusal in a row. */
    record Decision(boolean allowed, long retryAfterSeconds, boolean firstRejection) {
    }

    private final int capacity;
    private final double tokensPerNano;
    private final LongSupplier nanoClock;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private volatile long lastCleanup;

    RateLimiter(int requests, Duration window, LongSupplier nanoClock) {
        if (requests < 1 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("A rate limit needs at least 1 request and a positive window");
        }
        this.capacity = requests;
        this.tokensPerNano = (double) requests / window.toNanos();
        this.nanoClock = nanoClock;
        this.lastCleanup = nanoClock.getAsLong();
    }

    Decision tryAcquire(String key) {
        long now = nanoClock.getAsLong();
        if (buckets.size() > MAX_TRACKED_CLIENTS) {
            removeIdleBuckets(now);
        }
        return buckets.computeIfAbsent(key, k -> new Bucket(now)).tryAcquire(now);
    }

    int trackedClients() {
        return buckets.size();
    }

    private void removeIdleBuckets(long now) {
        if (now - lastCleanup < CLEANUP_INTERVAL_NANOS) {
            return;
        }
        lastCleanup = now;
        buckets.values().removeIf(bucket -> bucket.isFull(now));
    }

    private final class Bucket {

        private double tokens = capacity;
        private long lastRefill;
        private boolean rejectedSinceLastSuccess;

        Bucket(long now) {
            this.lastRefill = now;
        }

        synchronized Decision tryAcquire(long now) {
            refill(now);
            if (tokens >= 1) {
                tokens -= 1;
                rejectedSinceLastSuccess = false;
                return new Decision(true, 0, false);
            }
            boolean first = !rejectedSinceLastSuccess;
            rejectedSinceLastSuccess = true;
            long retryAfterSeconds = (long) Math.ceil((1 - tokens) / tokensPerNano / 1_000_000_000d);
            return new Decision(false, Math.max(1, retryAfterSeconds), first);
        }

        synchronized boolean isFull(long now) {
            refill(now);
            return tokens >= capacity;
        }

        private void refill(long now) {
            tokens = Math.min(capacity, tokens + (now - lastRefill) * tokensPerNano);
            lastRefill = now;
        }
    }
}
