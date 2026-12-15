package io.github.luisfcalmeida.adoptionplatform.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The React app (built from {@code frontend/} into {@code static/}) handles its own pages in the browser.
 * A page opened directly or reloaded still has to return the app's {@code index.html}; only the app's real
 * routes do, so any other path keeps the default answer. Keep in step with the routes in {@code frontend/src/App.tsx}
 * and with SecurityConfig.
 */
@Controller
public class FrontendController {

    @GetMapping({"/", "/animals/{id}"})
    public String page() {
        return "forward:/index.html";
    }
}
