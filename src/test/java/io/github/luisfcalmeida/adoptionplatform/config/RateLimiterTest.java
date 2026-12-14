package io.github.luisfcalmeida.adoptionplatform.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterTest {

    /** A fake clock (in nanoseconds) the tests move forward by hand. */
    private final AtomicLong now = new AtomicLong();
    private final RateLimiter limiter = new RateLimiter(3, Duration.ofSeconds(60), now::get);

    private void advance(Duration duration) {
        now.addAndGet(duration.toNanos());
    }

    @Test
    void allowsUpToTheLimitThenRefuses() {
        IntStream.range(0, 3).forEach(i -> assertThat(limiter.tryAcquire("a").allowed()).isTrue());

        RateLimiter.Decision refused = limiter.tryAcquire("a");

        assertThat(refused.allowed()).isFalse();
        assertThat(refused.retryAfterSeconds()).isEqualTo(20); // 3 per 60 s: one new request every 20 s
    }

    @Test
    void refillsOverTime() {
        IntStream.range(0, 3).forEach(i -> limiter.tryAcquire("a"));

        advance(Duration.ofSeconds(19));
        assertThat(limiter.tryAcquire("a").allowed()).isFalse();

        advance(Duration.ofSeconds(1));
        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
    }

    @Test
    void clientsHaveSeparateLimits() {
        IntStream.range(0, 3).forEach(i -> limiter.tryAcquire("a"));

        assertThat(limiter.tryAcquire("a").allowed()).isFalse();
        assertThat(limiter.tryAcquire("b").allowed()).isTrue();
    }

    @Test
    void onlyTheFirstRefusalInARowIsMarkedForLogging() {
        IntStream.range(0, 3).forEach(i -> limiter.tryAcquire("a"));

        assertThat(limiter.tryAcquire("a").firstRejection()).isTrue();
        assertThat(limiter.tryAcquire("a").firstRejection()).isFalse();

        advance(Duration.ofSeconds(20));
        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
        assertThat(limiter.tryAcquire("a").firstRejection()).isTrue();
    }

    @Test
    void dropsIdleClientsWhenTrackingTooMany() {
        IntStream.rangeClosed(0, RateLimiter.MAX_TRACKED_CLIENTS).forEach(i -> limiter.tryAcquire("client-" + i));
        assertThat(limiter.trackedClients()).isEqualTo(RateLimiter.MAX_TRACKED_CLIENTS + 1);

        advance(Duration.ofSeconds(60)); // every bucket is full again
        limiter.tryAcquire("newcomer");

        assertThat(limiter.trackedClients()).isEqualTo(1);
    }

    @Test
    void rejectsAnInvalidConfiguration() {
        assertThatThrownBy(() -> new RateLimiter(0, Duration.ofSeconds(60), now::get))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimiter(5, Duration.ZERO, now::get))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
