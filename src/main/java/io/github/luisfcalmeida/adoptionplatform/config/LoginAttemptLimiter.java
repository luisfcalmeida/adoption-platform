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
 * TOTP codes have their own, smaller budget: they're only tried after the right password, and a normal
 * login spends one of each. At 5 codes per 15 minutes, someone who has the password gets 480 guesses a day,
 * each with at most 3 in a million chances (a code from the current step or one either side): about 0.14%
 * a day, and every refused code is logged.
 * <p>
 * It never locks an account for good: the limit refills over time, so an attacker can only slow an
 * account's logins down for a few minutes, not lock its owner out (ASVS V6.1.1).
 */
@Component
public class LoginAttemptLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptLimiter.class);

    private final RateLimiter passwordLimiter;
    private final RateLimiter codeLimiter;

    public LoginAttemptLimiter(@Value("${app.rate-limit.login-per-account.requests:10}") int requests,
                               @Value("${app.rate-limit.login-per-account.window-seconds:900}") long windowSeconds,
                               @Value("${app.rate-limit.totp-per-account.requests:5}") int codeRequests,
                               @Value("${app.rate-limit.totp-per-account.window-seconds:900}") long codeWindowSeconds) {
        this.passwordLimiter = new RateLimiter(requests, Duration.ofSeconds(windowSeconds), System::nanoTime);
        this.codeLimiter = new RateLimiter(codeRequests, Duration.ofSeconds(codeWindowSeconds), System::nanoTime);
    }

    /** Counts one password attempt for this email, or throws a 429 if there were too many. */
    public void check(String email) {
        check(passwordLimiter, email, "password attempts");
    }

    /** Counts one TOTP code for this email, or throws a 429 if there were too many. */
    public void checkCode(String email) {
        check(codeLimiter, email, "TOTP codes");
    }

    private static void check(RateLimiter limiter, String email, String what) {
        RateLimiter.Decision decision = limiter.tryAcquire(email.toLowerCase(Locale.ROOT));
        if (!decision.allowed()) {
            if (decision.firstRejection()) {
                log.warn("Too many {} for one account; slowing it down", what);
            }
            throw new TooManyRequestsException(decision.retryAfterSeconds());
        }
    }
}
