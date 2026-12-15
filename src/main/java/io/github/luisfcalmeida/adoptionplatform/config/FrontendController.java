package io.github.luisfcalmeida.adoptionplatform.config;

import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.Arrays;
import java.util.List;

/**
 * The React app (built from {@code frontend/} into {@code static/}) handles its own pages in the browser.
 * A page opened directly or reloaded still has to return the app's {@code index.html}; only the app's real
 * routes do, so any other path keeps the default answer. {@link #PAGES} is the one list of those routes: the
 * mapping below, SecurityConfig and SecurityHeadersFilter all use it. Keep it in step with
 * {@code frontend/src/App.tsx}.
 */
@Controller
public class FrontendController {

    public static final String[] PAGES = {
            "/", "/animals/{id}",
            "/association", "/association/sign-in", "/association/account",
            "/association/animals", "/association/animals/{id}", "/association/applications",
    };

    private static final List<PathPattern> PAGE_PATTERNS =
            Arrays.stream(PAGES).map(PathPatternParser.defaultInstance::parse).toList();

    @GetMapping({
            "/", "/animals/{id}",
            "/association", "/association/sign-in", "/association/account",
            "/association/animals", "/association/animals/{id}", "/association/applications",
    })
    public String page() {
        return "forward:/index.html";
    }

    /** One of the app's pages (or the app itself, {@code /index.html}). */
    public static boolean isPage(String path) {
        if (path.equals("/index.html")) {
            return true;
        }
        PathContainer container = PathContainer.parsePath(path);
        return PAGE_PATTERNS.stream().anyMatch(pattern -> pattern.matches(container));
    }
}
