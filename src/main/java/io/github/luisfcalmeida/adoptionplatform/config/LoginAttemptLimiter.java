package io.github.luisfcalmeida.adoptionplatform.config;

import io.github.luisfcalmeida.adoptionplatform.exception.TooManyRequestsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * Limits password attempts per account, whatever the IP, against credential stuffing from many IPs
 * (the per-IP login limit is in {@link RateLimitFilter}).
 * <p>
 * It never locks an account for good: the limit refills over time, so an attacker can only slow an
 * account's logins down for a few minutes, not lock its owner out (ASVS V6.1.1).
 */
@Component
public class LoginAttemptLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptLimiter.class);

    private final RateLimiter limiter;

    public LoginAttemptLimiter(@Value("${app.rate-limit.login-per-account.requests:10}") int requests,
                               @Value("${app.rate-limit.login-per-account.window-seconds:900}") long windowSeconds) {
        this.limiter = new RateLimiter(requests, Duration.ofSeconds(windowSeconds), System::nanoTime);
    }

    /** Counts one password attempt for this email, or throws a 429 if there were too many. */
    public void check(String email) {
        RateLimiter.Decision decision = limiter.tryAcquire(email.toLowerCase(Locale.ROOT));
        if (!decision.allowed()) {
            if (decision.firstRejection()) {
                log.warn("Too many password attempts for one account; slowing it down");
            }
            throw new TooManyRequestsException(decision.retryAfterSeconds());
        }
    }
}
