package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.TooManyRequestsException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import io.github.luisfcalmeida.adoptionplatform.security.AccountSessions;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordEncoderConfig;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordHashing;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociation;
import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociationWithPasswordOnly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SessionController.class)
@TestSecurity.WithAppSecurity
@Import(PasswordEncoderConfig.class)
class SessionControllerTest {

    private static final String PASSWORD = "correct horse battery staple";
    private static final Instant T0 = Instant.parse("2026-12-15T10:00:00Z");
    private static String passwordHash;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountSessions accountSessions;

    @MockitoBean
    private AssociationRepository associationRepository;

    @MockitoBean
    private LoginAttemptLimiter loginAttemptLimiter;

    @MockitoBean
    private Clock clock;

    @BeforeAll
    static void hashPasswordOnce() {
        passwordHash = PasswordHashing.encoder().encode(PASSWORD);
    }

    @BeforeEach
    void setUp() {
        Association association = new Association("Happy Paws", "contact@happypaws.example", "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 1L);
        association.setInitialPassword(passwordHash, Instant.parse("2100-01-01T00:00:00Z"));
        association.changePassword(passwordHash);
        when(associationRepository.findById(1L)).thenReturn(Optional.of(association));
    }

    private static MockHttpServletRequestBuilder withPassword(MockHttpServletRequestBuilder request, String password) {
        return request.contentType(MediaType.APPLICATION_JSON).content("{\"password\": \"%s\"}".formatted(password));
    }

    @Test
    void listsTheSessionsWithHandlesOnly() throws Exception {
        when(accountSessions.list(eq(1L), any())).thenReturn(List.of(
                new AccountSessions.Info("h1", T0, T0.plusSeconds(60), "203.0.113.1", "Firefox", true)));

        mockMvc.perform(get("/api/auth/sessions").with(asAssociation()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("h1"))
                .andExpect(jsonPath("$[0].current").value(true))
                .andExpect(jsonPath("$[0].clientIp").value("203.0.113.1"))
                .andExpect(jsonPath("$[0].lastActiveAt").value("2026-12-15T10:01:00Z"));
    }

    @Test
    void needsAFullLogin() throws Exception {
        mockMvc.perform(get("/api/auth/sessions").with(asAssociationWithPasswordOnly())).andExpect(status().isForbidden());
        mockMvc.perform(withPassword(post("/api/auth/sessions/end-others"), PASSWORD).with(asAssociationWithPasswordOnly()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accountSessions);
    }

    @Test
    void endsAnotherSessionWithThePassword() throws Exception {
        when(accountSessions.end(eq(1L), eq("h2"), any())).thenReturn(Optional.of(
                new AccountSessions.Info("h2", T0, T0, null, null, false)));

        mockMvc.perform(withPassword(post("/api/auth/sessions/h2/end"), PASSWORD).with(asAssociation()))
                .andExpect(status().isNoContent());
    }

    @Test
    void wrongPasswordEndsNothing() throws Exception {
        mockMvc.perform(withPassword(post("/api/auth/sessions/h2/end"), "not the right password").with(asAssociation()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("is incorrect"));
        mockMvc.perform(withPassword(post("/api/auth/sessions/end-others"), "not the right password").with(asAssociation()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountSessions);
    }

    @Test
    void passwordIsRequired() throws Exception {
        mockMvc.perform(withPassword(post("/api/auth/sessions/end-others"), "").with(asAssociation()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());

        verifyNoInteractions(accountSessions);
    }

    @Test
    void attemptsCountTowardsTheAccountLoginLimit() throws Exception {
        doThrow(new TooManyRequestsException(300)).when(loginAttemptLimiter).check("contact@happypaws.example");

        mockMvc.perform(withPassword(post("/api/auth/sessions/end-others"), PASSWORD).with(asAssociation()))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(accountSessions);
    }

    @Test
    void unknownSessionReturns404() throws Exception {
        when(accountSessions.end(eq(1L), eq("gone"), any())).thenReturn(Optional.empty());

        mockMvc.perform(withPassword(post("/api/auth/sessions/gone/end"), PASSWORD).with(asAssociation()))
                .andExpect(status().isNotFound());
    }

    @Test
    void theCurrentSessionIsEndedWithLogoutInstead() throws Exception {
        when(accountSessions.end(eq(1L), eq("h1"), any())).thenReturn(Optional.of(
                new AccountSessions.Info("h1", T0, T0, null, null, true)));

        mockMvc.perform(withPassword(post("/api/auth/sessions/h1/end"), PASSWORD).with(asAssociation()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This is the current session. Use logout to end it."));
    }

    @Test
    void endsEveryOtherSession() throws Exception {
        when(accountSessions.endOthers(anyLong(), any())).thenReturn(2);

        mockMvc.perform(withPassword(post("/api/auth/sessions/end-others"), PASSWORD).with(asAssociation()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ended").value(2));

        verify(accountSessions).endOthers(eq(1L), any());
    }
}
