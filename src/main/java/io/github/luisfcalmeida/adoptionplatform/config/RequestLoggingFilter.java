package io.github.luisfcalmeida.adoptionplatform.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Gives every request an id and logs one line when it ends: method, path, status, duration and client IP.
 * <ul>
 *   <li>The id goes into the logging context (MDC), so every log line written during the request carries it,
 *       and back to the client in the {@code X-Request-Id} header, so an error can be matched to its log lines.</li>
 *   <li>The id is always generated here, never taken from the request, so clients can't inject values into logs.</li>
 *   <li>Only the path is logged, never the query string, headers or body.</li>
 * </ul>
 * Runs first, so the other filters' log lines (and their rejections) also carry the request id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    static final String REQUEST_ID = "requestId";
    static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    private final ClientIpResolver clientIpResolver;

    public RequestLoggingFilter(ClientIpResolver clientIpResolver) {
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        long start = System.nanoTime();

        MDC.put(REQUEST_ID, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("{} {} {} {}ms client={}", request.getMethod(), request.getRequestURI(), response.getStatus(),
                    durationMs, clientIpResolver.resolve(request));
            MDC.remove(REQUEST_ID);
        }
    }
}
