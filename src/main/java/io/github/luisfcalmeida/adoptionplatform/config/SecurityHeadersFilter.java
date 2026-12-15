package io.github.luisfcalmeida.adoptionplatform.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Adds security headers to every response, including error responses.
 * Runs before the other filters, so even a request they reject (e.g. a 413) gets the headers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    /** JSON and images need nothing from the browser: no scripts, no styles, no framing. */
    static final String API_CSP =
            "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

    /** Swagger UI is an HTML page: it may load its own scripts, styles and images, and call the API docs. */
    static final String SWAGGER_UI_CSP =
            "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
                    + "connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'; object-src 'none'";

    /**
     * The React app: its own scripts, styles, fonts, images and API calls only. No inline scripts or styles (the
     * Vite build has none), no other sites, no plugins, no framing.
     */
    static final String FRONTEND_CSP =
            "default-src 'none'; script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self'; connect-src 'self'; "
                    + "manifest-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'; object-src 'none'";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();

        // Browsers only honour HSTS over HTTPS; in production TLS ends at Render's proxy.
        response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Content-Security-Policy", contentSecurityPolicy(path));

        if (path.startsWith("/api/")) {
            // API responses may contain personal data (applications): never store them in any cache.
            response.setHeader("Cache-Control", "no-store");
        } else if (path.startsWith("/assets/")) {
            // Vite puts a content hash in every file name under /assets: a new build means new names.
            response.setHeader("Cache-Control", "public, max-age=31536000, immutable");
        } else if (isFrontendPage(path)) {
            // The app's index.html points at the current build's files: always check for a newer one.
            response.setHeader("Cache-Control", "no-cache");
        }

        filterChain.doFilter(request, response);
    }

    static String contentSecurityPolicy(String path) {
        if (path.startsWith("/swagger-ui")) {
            return SWAGGER_UI_CSP;
        }
        return isFrontendPage(path) || path.startsWith("/assets/") ? FRONTEND_CSP : API_CSP;
    }

    /** The React app's pages (see FrontendController). */
    static boolean isFrontendPage(String path) {
        return path.equals("/") || path.equals("/index.html") || path.matches("/animals/[^/]+");
    }
}
