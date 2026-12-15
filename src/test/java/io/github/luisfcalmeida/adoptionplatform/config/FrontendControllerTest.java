package io.github.luisfcalmeida.adoptionplatform.config;

import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/** The React app's pages are open to anyone and all return the app; nothing else opens up. */
@WebMvcTest(FrontendController.class)
@TestSecurity.WithAppSecurity
class FrontendControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void appPagesReturnTheAppWithoutLogin() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mockMvc.perform(get("/animals/2")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
    }

    @Test
    void associationPagesReturnTheAppToo() throws Exception {
        for (String page : new String[]{"/association", "/association/sign-in", "/association/account"}) {
            mockMvc.perform(get(page)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    void everyListedPageIsMapped() throws Exception {
        // PAGES and the @GetMapping list are written twice (annotations can't take an array constant).
        for (String page : FrontendController.PAGES) {
            mockMvc.perform(get(page.replace("{id}", "7"))).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    void knowsItsOwnPages() {
        assertThat(FrontendController.isPage("/")).isTrue();
        assertThat(FrontendController.isPage("/animals/7")).isTrue();
        assertThat(FrontendController.isPage("/association/account")).isTrue();
        assertThat(FrontendController.isPage("/animals")).isFalse();
        assertThat(FrontendController.isPage("/association/animals/new")).isTrue();
        assertThat(FrontendController.isPage("/association/other")).isFalse();
        assertThat(FrontendController.isPage("/association/animals/7/more")).isFalse();
        assertThat(FrontendController.isPage("/api/animals")).isFalse();
    }

    @Test
    void otherPathsStayDenied() throws Exception {
        mockMvc.perform(get("/animals")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/animals/2/edit")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/association/other")).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyGetIsOpen() throws Exception {
        mockMvc.perform(post("/").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/animals/2").with(csrf())).andExpect(status().isUnauthorized());
    }
}
