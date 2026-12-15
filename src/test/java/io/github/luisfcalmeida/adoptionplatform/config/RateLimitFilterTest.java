package io.github.luisfcalmeida.adoptionplatform.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private final AtomicLong now = new AtomicLong();
    // Small limits to keep the tests short: 5 API requests per minute, 2 submissions per hour, 3 logins per 15 minutes.
    private final RateLimitFilter filter = new RateLimitFilter(new ClientIpResolver("CF-Connecting-IP"),
            5, Duration.ofMinutes(1), 2, Duration.ofHours(1), 3, Duration.ofMinutes(15), now::get);

    private MockHttpServletResponse send(String method, String path, String clientIp) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.addHeader("CF-Connecting-IP", clientIp);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private MockHttpServletResponse submitApplication(String clientIp) throws Exception {
        return send("POST", "/api/animals/1/applications", clientIp);
    }

    @Test
    void refusesApiRequestsOverTheLimitWith429AndRetryAfter() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(send("GET", "/api/animals", "203.0.113.7").getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse refused = send("GET", "/api/animals", "203.0.113.7");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("12");
    }

    @Test
    void applicationSubmissionsHaveAStricterLimit() throws Exception {
        assertThat(submitApplication("203.0.113.7").getStatus()).isEqualTo(200);
        assertThat(submitApplication("203.0.113.7").getStatus()).isEqualTo(200);

        MockHttpServletResponse refused = submitApplication("203.0.113.7");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("1800");
        // Other API requests still go through.
        assertThat(send("GET", "/api/animals/1", "203.0.113.7").getStatus()).isEqualTo(200);
    }

    @Test
    void onlyPostToTheApplicationsPathCountsAsASubmission() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(send("POST", "/api/animals", "203.0.113.7").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void loginAttemptsHaveTheirOwnLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(send("POST", "/api/auth/login", "203.0.113.7").getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse refused = send("POST", "/api/auth/login", "203.0.113.7");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("300");
        assertThat(send("GET", "/api/auth/me", "203.0.113.7").getStatus()).isEqualTo(200);
    }

    @Test
    void eachClientIpHasItsOwnLimit() throws Exception {
        submitApplication("203.0.113.7");
        submitApplication("203.0.113.7");

        assertThat(submitApplication("203.0.113.7").getStatus()).isEqualTo(429);
        assertThat(submitApplication("198.51.100.9").getStatus()).isEqualTo(200);
    }

    @Test
    void requestsOutsideTheApiAreNotLimited() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(send("GET", "/swagger-ui/index.html", "203.0.113.7").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void limitRecoversAfterWaiting() throws Exception {
        for (int i = 0; i < 5; i++) {
            send("GET", "/api/animals", "203.0.113.7");
        }
        assertThat(send("GET", "/api/animals", "203.0.113.7").getStatus()).isEqualTo(429);

        now.addAndGet(Duration.ofSeconds(12).toNanos());

        assertThat(send("GET", "/api/animals", "203.0.113.7").getStatus()).isEqualTo(200);
    }
}
