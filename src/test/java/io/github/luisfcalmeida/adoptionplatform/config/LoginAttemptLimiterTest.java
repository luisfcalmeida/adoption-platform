package io.github.luisfcalmeida.adoptionplatform.config;

import io.github.luisfcalmeida.adoptionplatform.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptLimiterTest {

    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(3, 900);

    @Test
    void allowsUpToTheLimitThenAsksToWait() {
        for (int i = 0; i < 3; i++) {
            assertThatCode(() -> limiter.check("contact@happypaws.example")).doesNotThrowAnyException();
        }

        assertThatThrownBy(() -> limiter.check("contact@happypaws.example"))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isBetween(1L, 300L));
    }

    @Test
    void countsPerAccountIgnoringCase() {
        for (int i = 0; i < 3; i++) {
            limiter.check("Contact@HappyPaws.Example");
        }

        assertThatThrownBy(() -> limiter.check("contact@happypaws.example")).isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> limiter.check("other@example.org")).doesNotThrowAnyException();
    }
}
