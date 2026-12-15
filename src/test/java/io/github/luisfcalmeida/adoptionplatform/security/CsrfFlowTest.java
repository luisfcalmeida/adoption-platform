package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.controller.AuthController;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The CSRF protection as a browser meets it: the token comes in a cookie and must be sent back in a header.
 * <p>
 * Doesn't use Spring Security Test's {@code csrf()}: it swaps the CSRF repository for the rest of the Spring
 * context, so this class gets a context of its own (the property below) where that never happens.
 */
@WebMvcTest(AuthController.class)
@TestSecurity.WithAppSecurity
@Import({AuthenticationConfig.class, AssociationAccountService.class, PasswordEncoderConfig.class, PasswordPolicy.class})
@TestPropertySource(properties = "test.context=real-csrf-cookie")
class CsrfFlowTest {

    private static final String COOKIE = SecurityConfig.CSRF_COOKIE_NAME;
    private static final String HEADER = SecurityConfig.CSRF_HEADER_NAME;
    private static final String EMAIL = "contact@happypaws.example";
    private static final String PASSWORD = "correct horse battery staple";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssociationRepository associationRepository;

    @MockitoBean
    private LoginAttemptLimiter loginAttemptLimiter;

    @MockitoBean
    private AccountSessions accountSessions;

    @BeforeEach
    void setUp() {
        Association association = new Association("Happy Paws", EMAIL, "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 1L);
        association.setInitialPassword(PasswordHashing.encoder().encode(PASSWORD), Instant.now().plus(Duration.ofHours(1)));
        association.changePassword(association.getPasswordHash());
        when(associationRepository.findByEmail(EMAIL)).thenReturn(Optional.of(association));
        when(associationRepository.findById(1L)).thenReturn(Optional.of(association));
    }

    @Test
    void csrfEndpointSetsAReadableSecureCookie() throws Exception {
        Cookie cookie = fetchCsrfCookie();

        assertThat(cookie.getValue()).isNotBlank();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.isHttpOnly()).as("the frontend must read it").isFalse();
        assertThat(cookie.getPath()).isEqualTo("/");
        assertThat(cookie.getDomain()).isNull();
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
    }

    @Test
    void loginWorksWithTheTokenFromTheCookieInTheHeader() throws Exception {
        Cookie cookie = fetchCsrfCookie();

        MvcResult result = mockMvc.perform(login().cookie(cookie).header(HEADER, cookie.getValue()))
                .andExpect(status().isOk())
                .andReturn();

        Cookie afterLogin = result.getResponse().getCookie(COOKIE);
        assertThat(afterLogin).as("the old token is cleared at login").isNotNull();
        assertThat(afterLogin.getMaxAge()).isZero();
    }

    @Test
    void cookieWithoutTheHeaderIsRefused() throws Exception {
        mockMvc.perform(login().cookie(fetchCsrfCookie())).andExpect(status().isForbidden());
    }

    @Test
    void headerThatDoesNotMatchTheCookieIsRefused() throws Exception {
        mockMvc.perform(login().cookie(fetchCsrfCookie()).header(HEADER, "made-up-token")).andExpect(status().isForbidden());
    }

    @Test
    void headerWithoutTheCookieIsRefused() throws Exception {
        String token = fetchCsrfCookie().getValue();

        mockMvc.perform(login().header(HEADER, token)).andExpect(status().isForbidden());
    }

    @Test
    void tokenIsNotTiedToTheSession() throws Exception {
        // The token isn't tied to the session: what protects is that another site can neither read the cookie
        // nor set the header. A token and cookie that match are accepted with any session.
        Cookie cookie = fetchCsrfCookie();

        mockMvc.perform(login().session(new MockHttpSession()).cookie(cookie).header(HEADER, cookie.getValue()))
                .andExpect(status().isOk());
    }

    private Cookie fetchCsrfCookie() throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie(COOKIE);
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private static MockHttpServletRequestBuilder login() {
        return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(EMAIL, PASSWORD));
    }
}
