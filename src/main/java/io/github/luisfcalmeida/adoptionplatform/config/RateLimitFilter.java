package io.github.luisfcalmeida.adoptionplatform.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Limits how many requests each client IP can make, so one client can't flood the API or the database.
 * <ul>
 *   <li>Every {@code /api/**} request counts towards the general limit.</li>
 *   <li>Submitting an adoption application also counts towards a much stricter limit, because each one
 *       stores personal data and reaches an association.</li>
 *   <li>Login attempts have their own limit per IP, against password guessing (the per-account limit is in
 *       {@link LoginAttemptLimiter}).</li>
 * </ul>
 * A refused request gets a 429 with a {@code Retry-After} header (in seconds), in the {@code ErrorResponse} format.
 * Only the first refusal in a row is logged, so a flood of requests can't flood the logs.
 * Runs after the security headers, so 429s carry them, and before the body is read.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 15)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private static final Pattern APPLICATION_SUBMISSION = Pattern.compile("^/api/animals/[^/]+/applications/?$");
    private static final String LOGIN_PATH = "/api/auth/login";

    private final ClientIpResolver clientIpResolver;
    private final RateLimiter apiLimiter;
    private final RateLimiter applicationLimiter;
    private final RateLimiter loginLimiter;

    @Autowired
    public RateLimitFilter(ClientIpResolver clientIpResolver,
                           @Value("${app.rate-limit.api.requests:120}") int apiRequests,
                           @Value("${app.rate-limit.api.window-seconds:60}") long apiWindowSeconds,
                           @Value("${app.rate-limit.applications.requests:10}") int applicationRequests,
                           @Value("${app.rate-limit.applications.window-seconds:3600}") long applicationWindowSeconds,
                           @Value("${app.rate-limit.login.requests:10}") int loginRequests,
                           @Value("${app.rate-limit.login.window-seconds:900}") long loginWindowSeconds) {
        this(clientIpResolver, apiRequests, Duration.ofSeconds(apiWindowSeconds),
                applicationRequests, Duration.ofSeconds(applicationWindowSeconds),
                loginRequests, Duration.ofSeconds(loginWindowSeconds), System::nanoTime);
    }

    RateLimitFilter(ClientIpResolver clientIpResolver, int apiRequests, Duration apiWindow,
                    int applicationRequests, Duration applicationWindow,
                    int loginRequests, Duration loginWindow, LongSupplier nanoClock) {
        this.clientIpResolver = clientIpResolver;
        this.apiLimiter = new RateLimiter(apiRequests, apiWindow, nanoClock);
        this.applicationLimiter = new RateLimiter(applicationRequests, applicationWindow, nanoClock);
        this.loginLimiter = new RateLimiter(loginRequests, loginWindow, nanoClock);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String client = clientIpResolver.resolve(request);

        if (refused(apiLimiter, "API", client, response)) {
            return;
        }
        if (isApplicationSubmission(request) && refused(applicationLimiter, "application submission", client, response)) {
            return;
        }
        if (isLogin(request) && refused(loginLimiter, "login", client, response)) {
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isApplicationSubmission(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && APPLICATION_SUBMISSION.matcher(request.getRequestURI()).matches();
    }

    private static boolean isLogin(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && LOGIN_PATH.equals(request.getRequestURI());
    }

    private static boolean refused(RateLimiter limiter, String limitName, String client, HttpServletResponse response)
            throws IOException {
        RateLimiter.Decision decision = limiter.tryAcquire(client);
        if (decision.allowed()) {
            return false;
        }
        if (decision.firstRejection()) {
            log.warn("Rate limit exceeded ({} limit) client={}", limitName, client);
        }
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
        // Forwarded to /error, which ApiErrorController answers in the ErrorResponse format.
        response.sendError(HttpStatus.TOO_MANY_REQUESTS.value());
        return true;
    }
}
