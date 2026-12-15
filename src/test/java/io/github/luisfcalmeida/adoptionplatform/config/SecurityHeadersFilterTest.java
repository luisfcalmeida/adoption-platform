package io.github.luisfcalmeida.adoptionplatform.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityHeadersFilterTest {

    private final SecurityHeadersFilter filter = new SecurityHeadersFilter();

    private MockHttpServletResponse responseFor(String path) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", path), response, new MockFilterChain());
        return response;
    }

    @Test
    void apiResponsesGetAllHeadersAndAreNeverStored() throws Exception {
        MockHttpServletResponse response = responseFor("/api/animals");

        assertThat(response.getHeader("Strict-Transport-Security")).isEqualTo("max-age=31536000; includeSubDomains");
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.API_CSP);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    }

    @Test
    void apiPolicyBlocksScriptsFramingAndBaseTags() throws Exception {
        String csp = responseFor("/api/animals").getHeader("Content-Security-Policy");

        assertThat(csp).contains("default-src 'none'", "frame-ancestors 'none'", "base-uri 'none'");
    }

    @Test
    void photosGetSecurityHeadersButStayCacheable() throws Exception {
        MockHttpServletResponse response = responseFor("/images/buddy.jpg");

        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.API_CSP);
        assertThat(response.getHeader("Cache-Control")).isNull();
    }

    @Test
    void swaggerUiGetsItsOwnPolicyThatStillForbidsFraming() throws Exception {
        MockHttpServletResponse response = responseFor("/swagger-ui/index.html");

        assertThat(response.getHeader("Content-Security-Policy"))
                .isEqualTo(SecurityHeadersFilter.SWAGGER_UI_CSP)
                .contains("frame-ancestors 'none'", "object-src 'none'", "base-uri 'none'")
                .doesNotContain("'unsafe-eval'");
        assertThat(response.getHeader("Strict-Transport-Security")).isNotNull();
    }

    @Test
    void frontendPagesGetTheirOwnStrictPolicyAndAreRevalidated() throws Exception {
        for (String page : new String[]{"/", "/index.html", "/animals/2", "/association", "/association/sign-in"}) {
            MockHttpServletResponse response = responseFor(page);

            assertThat(response.getHeader("Content-Security-Policy")).as(page)
                    .isEqualTo(SecurityHeadersFilter.FRONTEND_CSP)
                    .contains("script-src 'self'", "style-src 'self'", "font-src 'self'", "connect-src 'self'", "frame-ancestors 'none'",
                            "object-src 'none'", "base-uri 'none'")
                    .doesNotContain("unsafe-inline", "unsafe-eval", "*", "http");
            assertThat(response.getHeader("Cache-Control")).as(page).isEqualTo("no-cache");
        }
    }

    @Test
    void frontendBuildFilesAreCachedForAYear() throws Exception {
        MockHttpServletResponse response = responseFor("/assets/index-BdCKKFw0.js");

        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.FRONTEND_CSP);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("public, max-age=31536000, immutable");
    }

    @Test
    void otherPathsKeepTheApiPolicy() throws Exception {
        for (String path : new String[]{"/animals", "/animals/2/apply", "/v3/api-docs", "/whatever"}) {
            assertThat(responseFor(path).getHeader("Content-Security-Policy")).as(path).isEqualTo(SecurityHeadersFilter.API_CSP);
        }
    }
}
