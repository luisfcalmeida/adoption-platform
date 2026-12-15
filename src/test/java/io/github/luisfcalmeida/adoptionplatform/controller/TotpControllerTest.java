package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.exception.TooManyRequestsException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import io.github.luisfcalmeida.adoptionplatform.security.totp.TotpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociationThatMustChangePassword;
import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociationWithPasswordOnly;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TotpController.class)
@TestSecurity.WithAppSecurity
class TotpControllerTest {

    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TotpService totpService;

    @MockitoBean
    private AssociationRepository associationRepository;

    @MockitoBean
    private LoginAttemptLimiter loginAttemptLimiter;

    @MockitoBean
    private Clock clock;

    private Association association;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-15T10:00:00Z"));
        association = new Association("Happy Paws", "contact@happypaws.example", "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 1L);
        association.setInitialPassword("{bcrypt}hash", Instant.parse("2100-01-01T00:00:00Z"));
        association.changePassword("{bcrypt}hash");
        when(associationRepository.findById(1L)).thenReturn(Optional.of(association));
    }

    /** Each request from its own IP, so the per-IP API limit (RateLimitFilter) doesn't add up across tests. */
    private static MockHttpServletRequestBuilder postCode(String path, String code) {
        return post(path).header("CF-Connecting-IP", "198.51.100." + NEXT_IP.getAndIncrement() % 250)
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"%s\"}".formatted(code));
    }

    private static java.util.List<String> authoritiesIn(MvcResult result) {
        SecurityContext context = (SecurityContext) result.getRequest().getSession()
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        return context.getAuthentication().getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Nested
    class EnterCode {

        @Test
        void rightCodeGivesFullAccessUnderANewSessionId() throws Exception {
            association.confirmTotp();
            when(totpService.verify(any(), anyString())).thenReturn(true);
            MockHttpSession session = new MockHttpSession();
            String idBefore = session.getId();

            MvcResult result = mockMvc.perform(postCode("/api/auth/totp", "123456").session(session).with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isNoContent())
                    .andReturn();

            assertThat(result.getRequest().getSession().getId()).isNotEqualTo(idBefore);
            assertThat(authoritiesIn(result)).contains(
                    AssociationAccount.ROLE_ASSOCIATION, AssociationAccount.FACTOR_PASSWORD, AssociationAccount.FACTOR_TOTP);
            verify(loginAttemptLimiter).checkCode("contact@happypaws.example");
        }

        @Test
        void wrongCodeReturns400() throws Exception {
            association.confirmTotp();
            when(totpService.verify(any(), anyString())).thenReturn(false);

            mockMvc.perform(postCode("/api/auth/totp", "123456").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.code").value("is incorrect, expired or already used"));
        }

        @Test
        void codeMustBeSixDigits() throws Exception {
            mockMvc.perform(postCode("/api/auth/totp", "12345a").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.code").value("must be 6 digits"));

            verifyNoInteractions(totpService);
        }

        @Test
        void attemptsCountTowardsTheAccountLoginLimit() throws Exception {
            doThrow(new TooManyRequestsException(300)).when(loginAttemptLimiter).checkCode(anyString());

            mockMvc.perform(postCode("/api/auth/totp", "123456").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isTooManyRequests());

            verifyNoInteractions(totpService);
        }

        @Test
        void totpNotSetUpReturns409() throws Exception {
            when(totpService.verify(any(), anyString())).thenThrow(new BusinessRuleException("TOTP is not set up yet."));

            mockMvc.perform(postCode("/api/auth/totp", "123456").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isConflict());
        }

        @Test
        void notLoggedInReturns401AndWithoutCsrf403() throws Exception {
            mockMvc.perform(postCode("/api/auth/totp", "123456").with(csrf())).andExpect(status().isUnauthorized());
            mockMvc.perform(postCode("/api/auth/totp", "123456").with(asAssociationWithPasswordOnly()).with(csrf().useInvalidToken()))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(totpService);
        }
    }

    @Nested
    class Setup {

        @Test
        void returnsTheSecretAndUri() throws Exception {
            when(totpService.startSetup(any())).thenReturn(new TotpService.Setup("JBSWY3DPEHPK3PXP", "otpauth://totp/x"));

            mockMvc.perform(post("/api/auth/totp/setup").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.secret").value("JBSWY3DPEHPK3PXP"))
                    .andExpect(jsonPath("$.otpauthUri").value("otpauth://totp/x"));
        }

        @Test
        void initialPasswordMustBeChangedFirst() throws Exception {
            mockMvc.perform(post("/api/auth/totp/setup").with(asAssociationThatMustChangePassword()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(postCode("/api/auth/totp/setup/confirm", "123456").with(asAssociationThatMustChangePassword()))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(totpService);
        }

        @Test
        void alreadySetUpReturns409() throws Exception {
            when(totpService.startSetup(any())).thenThrow(new BusinessRuleException("TOTP is already set up."));

            mockMvc.perform(post("/api/auth/totp/setup").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("TOTP is already set up."));
        }

        @Test
        void confirmingWithTheRightCodeGivesFullAccess() throws Exception {
            when(totpService.confirmSetup(any(), anyString())).thenReturn(true);

            MvcResult result = mockMvc.perform(postCode("/api/auth/totp/setup/confirm", "123456").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isNoContent())
                    .andReturn();

            assertThat(authoritiesIn(result)).contains(AssociationAccount.FACTOR_TOTP);
        }

        @Test
        void confirmingWithAWrongCodeReturns400() throws Exception {
            when(totpService.confirmSetup(any(), anyString())).thenReturn(false);

            mockMvc.perform(postCode("/api/auth/totp/setup/confirm", "123456").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.code").exists());
            verify(associationRepository, never()).save(any());
        }
    }
}
