package io.github.luisfcalmeida.adoptionplatform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Ends a session 12 hours after login, however active it is (ASVS V7.3.2). Spring Session only knows
 * the inactivity timeout (30 minutes), so the login time is kept in the session and checked here.
 * <p>
 * Not a {@code @Component}: it's added to the security filter chain only, so it doesn't run twice.
 */
public class AbsoluteSessionTimeoutFilter extends OncePerRequestFilter {

    public static final String LOGGED_IN_AT = AbsoluteSessionTimeoutFilter.class.getName() + ".LOGGED_IN_AT";
    public static final Duration MAX_SESSION_LIFETIME = Duration.ofHours(12);

    private static final Logger log = LoggerFactory.getLogger(AbsoluteSessionTimeoutFilter.class);

    private final Clock clock;

    public AbsoluteSessionTimeoutFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(LOGGED_IN_AT) instanceof Instant loggedInAt
                && !clock.instant().isBefore(loggedInAt.plus(MAX_SESSION_LIFETIME))) {
            session.invalidate();
            SecurityContextHolder.clearContext();
            log.info("Session ended: {} since login", MAX_SESSION_LIFETIME);
        }
        filterChain.doFilter(request, response);
    }
}
