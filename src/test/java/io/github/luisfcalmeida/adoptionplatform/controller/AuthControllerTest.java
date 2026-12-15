package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.TooManyRequestsException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import io.github.luisfcalmeida.adoptionplatform.security.AbsoluteSessionTimeoutFilter;
import io.github.luisfcalmeida.adoptionplatform.security.AccountSessions;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccountService;
import io.github.luisfcalmeida.adoptionplatform.security.AuthenticationConfig;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordEncoderConfig;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordHashing;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordPolicy;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@TestSecurity.WithAppSecurity
@Import({AuthenticationConfig.class, AssociationAccountService.class, PasswordEncoderConfig.class, PasswordPolicy.class})
class AuthControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final String PASSWORD = "correct horse battery staple";
    private static final String EMAIL = "contact@happypaws.example";
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    private static String passwordHash;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssociationRepository associationRepository;

    @MockitoBean
    private Clock clock;

    @MockitoBean
    private LoginAttemptLimiter loginAttemptLimiter;

    @MockitoBean
    private AccountSessions accountSessions;

    private Association association;

    @BeforeAll
    static void hashPasswordOnce() {
        passwordHash = PasswordHashing.encoder().encode(PASSWORD);
    }

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
        association = new Association("Happy Paws", EMAIL, "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 1L);
        association.setInitialPassword(passwordHash, NOW.plus(Duration.ofHours(24)));
        association.changePassword(passwordHash);
        when(associationRepository.findByEmail(EMAIL)).thenReturn(Optional.of(association));
        when(associationRepository.findById(1L)).thenReturn(Optional.of(association));
        when(associationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    /** Each request from its own IP, so the per-IP login limit (RateLimitFilter) doesn't add up across tests. */
    private static MockHttpServletRequestBuilder fromNewIp(MockHttpServletRequestBuilder request) {
        return request.header("CF-Connecting-IP", "198.51.100." + NEXT_IP.getAndIncrement() % 250);
    }

    private static MockHttpServletRequestBuilder login(String email, String password) {
        return fromNewIp(post("/api/auth/login")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
    }

    @Nested
    class Login {

        @Test
        void correctPasswordStartsASessionWithANewId() throws Exception {
            MockHttpSession session = new MockHttpSession();
            String idBeforeLogin = session.getId();

            MvcResult result = mockMvc.perform(login(EMAIL, PASSWORD).session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.email").value(EMAIL))
                    .andExpect(jsonPath("$.mustChangePassword").value(false))
                    .andExpect(jsonPath("$.nextStep").value("SET_UP_TOTP"))
                    .andReturn();

            MockHttpServletRequest request = result.getRequest();
            assertThat(request.getSession().getId()).isNotEqualTo(idBeforeLogin);
            assertThat(request.getSession().getAttribute(AbsoluteSessionTimeoutFilter.LOGGED_IN_AT)).isEqualTo(NOW);
            verify(accountSessions).registerLogin(any(), eq(1L));
            SecurityContext context = (SecurityContext) request.getSession()
                    .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            AssociationAccount account = (AssociationAccount) context.getAuthentication().getPrincipal();
            assertThat(account.getId()).isEqualTo(1L);
            assertThat(account.getPassword()).as("hash erased before it's stored in the session").isNull();
            assertThat(context.getAuthentication().getAuthorities()).extracting("authority")
                    .contains(AssociationAccount.ROLE_ASSOCIATION, AssociationAccount.FACTOR_PASSWORD)
                    .doesNotContain(AssociationAccount.PASSWORD_CHANGE_REQUIRED, AssociationAccount.FACTOR_TOTP);
        }

        @Test
        void withTotpSetUpTheNextStepIsTheCode() throws Exception {
            association.startTotpEnrolment("encrypted");
            association.confirmTotp();

            mockMvc.perform(login(EMAIL, PASSWORD))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totpSetUp").value(true))
                    .andExpect(jsonPath("$.nextStep").value("ENTER_TOTP_CODE"));
        }

        @Test
        void emailIsCaseInsensitive() throws Exception {
            mockMvc.perform(login("Contact@HappyPaws.Example", PASSWORD)).andExpect(status().isOk());
        }

        @Test
        void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
            String wrongPassword = mockMvc.perform(login(EMAIL, "not the right password at all"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password."))
                    .andReturn().getResponse().getContentAsString();
            String unknownEmail = mockMvc.perform(login("nobody@example.org", PASSWORD))
                    .andExpect(status().isUnauthorized())
                    .andReturn().getResponse().getContentAsString();

            assertThat(unknownEmail).isEqualTo(wrongPassword);
        }

        @Test
        void accountWithoutAPasswordCannotLogIn() throws Exception {
            ReflectionTestUtils.setField(association, "passwordHash", null);

            mockMvc.perform(login(EMAIL, PASSWORD))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password."));
        }

        @Test
        void disabledAccountCannotLogInAndIsNotRevealed() throws Exception {
            association.setEnabled(false);

            mockMvc.perform(login(EMAIL, PASSWORD))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password."));
        }

        @Test
        void expiredInitialPasswordIsRefusedOnlyOnceThePasswordMatched() throws Exception {
            association.setInitialPassword(passwordHash, NOW.minusSeconds(1));

            mockMvc.perform(login(EMAIL, PASSWORD))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Your initial password has expired. Ask the operator for a new one."));
            mockMvc.perform(login(EMAIL, "not the right password at all"))
                    .andExpect(jsonPath("$.message").value("Invalid email or password."));
        }

        @Test
        void initialPasswordLogsInWithPasswordChangeRequired() throws Exception {
            association.setInitialPassword(passwordHash, NOW.plus(Duration.ofHours(1)));

            mockMvc.perform(login(EMAIL, PASSWORD))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.mustChangePassword").value(true))
                    .andExpect(jsonPath("$.nextStep").value("CHANGE_PASSWORD"));
        }

        @Test
        void passwordOver72BytesIsRefusedWithoutHashing() throws Exception {
            mockMvc.perform(login(EMAIL, "é".repeat(40)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password."));

            verify(associationRepository, never()).findByEmail(EMAIL.toUpperCase());
        }

        @Test
        void missingCsrfTokenReturns403() throws Exception {
            mockMvc.perform(fromNewIp(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(EMAIL, PASSWORD)))
                    .andExpect(status().isForbidden());
        }

        @Test
        void malformedEmailReturns400() throws Exception {
            mockMvc.perform(login("not-an-email", PASSWORD))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.email").exists());
        }

        @Test
        void tooManyAttemptsOnTheAccountReturn429BeforeCheckingThePassword() throws Exception {
            doThrow(new TooManyRequestsException(300)).when(loginAttemptLimiter).check(EMAIL);

            mockMvc.perform(login(EMAIL, PASSWORD))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Retry-After", "300"))
                    .andExpect(jsonPath("$.message").value("Too many requests"));

            verify(associationRepository, never()).findByEmail(EMAIL);
        }
    }

    @Nested
    class Me {

        @Test
        void returnsTheLoggedInAssociation() throws Exception {
            mockMvc.perform(get("/api/auth/me").with(TestSecurity.asAssociation()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Happy Paws"))
                    .andExpect(jsonPath("$.email").value(EMAIL));
        }

        @Test
        void notLoggedInReturns401() throws Exception {
            mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        }

        @Test
        void sessionEnds12HoursAfterLoginEvenIfActive() throws Exception {
            MockHttpSession session = loggedInSession(NOW.minus(Duration.ofHours(12)));

            mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
            assertThat(session.isInvalid()).isTrue();
        }

        @Test
        void sessionStillWorksJustBefore12Hours() throws Exception {
            MockHttpSession session = loggedInSession(NOW.minus(Duration.ofHours(12)).plusSeconds(1));

            mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
        }

        @Test
        void saysWhatIsStillNeeded() throws Exception {
            association.startTotpEnrolment("encrypted");
            association.confirmTotp();

            mockMvc.perform(get("/api/auth/me").with(TestSecurity.asAssociationWithPasswordOnly()))
                    .andExpect(jsonPath("$.nextStep").value("ENTER_TOTP_CODE"));
            mockMvc.perform(get("/api/auth/me").with(TestSecurity.asAssociation()))
                    .andExpect(jsonPath("$.nextStep").value("NONE"));
        }

        private MockHttpSession loggedInSession(Instant loggedInAt) {
            AssociationAccount account = TestSecurity.account(false);
            MockHttpSession session = new MockHttpSession();
            List<GrantedAuthority> authorities = new ArrayList<>(account.getAuthorities());
            authorities.add(FactorGrantedAuthority.fromAuthority(AssociationAccount.FACTOR_PASSWORD));
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                    UsernamePasswordAuthenticationToken.authenticated(account, null, authorities)));
            session.setAttribute(AbsoluteSessionTimeoutFilter.LOGGED_IN_AT, loggedInAt);
            return session;
        }
    }

    @Nested
    class ChangePassword {

        private static final String NEW_PASSWORD = "purple elephants juggle quietly";

        private MockHttpServletRequestBuilder change(String current, String next) {
            return fromNewIp(post("/api/auth/password")).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"currentPassword\": \"%s\", \"newPassword\": \"%s\"}".formatted(current, next));
        }

        @Test
        void changesThePasswordAndGivesFullAccess() throws Exception {
            association.setInitialPassword(passwordHash, NOW.plus(Duration.ofHours(1)));
            MockHttpSession session = new MockHttpSession();
            String idBefore = session.getId();

            MvcResult result = mockMvc.perform(change(PASSWORD, NEW_PASSWORD).session(session)
                            .with(TestSecurity.asAssociationThatMustChangePassword()))
                    .andExpect(status().isNoContent())
                    .andReturn();

            assertThat(association.isMustChangePassword()).isFalse();
            assertThat(PasswordHashing.encoder().matches(NEW_PASSWORD, association.getPasswordHash())).isTrue();
            HttpSessionAssertions.assertAuthorities(result);
            assertThat(result.getRequest().getSession().getId()).isNotEqualTo(idBefore);
            verify(accountSessions).endOthers(eq(1L), any());
        }

        @Test
        void afterTheInitialPasswordTheSessionStillNeedsTotp() throws Exception {
            association.setInitialPassword(passwordHash, NOW.plus(Duration.ofHours(1)));

            MvcResult result = mockMvc.perform(change(PASSWORD, NEW_PASSWORD).with(TestSecurity.asAssociationThatMustChangePassword()))
                    .andExpect(status().isNoContent())
                    .andReturn();

            SecurityContext context = (SecurityContext) result.getRequest().getSession()
                    .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            assertThat(context.getAuthentication().getAuthorities()).extracting("authority")
                    .contains(AssociationAccount.FACTOR_PASSWORD)
                    .doesNotContain(AssociationAccount.FACTOR_TOTP);
        }

        /** A stolen password alone mustn't be enough to lock the owner out by changing it. */
        @Test
        void aChosenPasswordCanOnlyBeChangedAfterTheTotpCode() throws Exception {
            mockMvc.perform(change(PASSWORD, NEW_PASSWORD).with(TestSecurity.asAssociationWithPasswordOnly()))
                    .andExpect(status().isForbidden());

            verify(associationRepository, never()).save(any());
        }

        @Test
        void attemptsCountTowardsTheAccountLoginLimit() throws Exception {
            doThrow(new TooManyRequestsException(300)).when(loginAttemptLimiter).check(EMAIL);

            mockMvc.perform(change(PASSWORD, NEW_PASSWORD).with(TestSecurity.asAssociation()))
                    .andExpect(status().isTooManyRequests());

            verify(associationRepository, never()).save(any());
        }

        @Test
        void wrongCurrentPasswordReturns400() throws Exception {
            mockMvc.perform(change("not the right password at all", NEW_PASSWORD).with(TestSecurity.asAssociation()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.currentPassword").value("is incorrect"));

            verify(associationRepository, never()).save(any());
            verify(accountSessions, never()).endOthers(anyLong(), any());
        }

        @Test
        void newPasswordMustFollowThePolicy() throws Exception {
            mockMvc.perform(change(PASSWORD, "happypaws12345").with(TestSecurity.asAssociation()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.newPassword").value(org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.containsString("must be at least 15 characters"),
                            org.hamcrest.Matchers.containsString("must not contain"))));

            verify(associationRepository, never()).save(any());
        }

        @Test
        void newPasswordMustDifferFromTheCurrentOne() throws Exception {
            mockMvc.perform(change(PASSWORD, PASSWORD).with(TestSecurity.asAssociation()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.newPassword").value(
                            org.hamcrest.Matchers.containsString("must be different from the current password")));
        }

        @Test
        void notLoggedInReturns401() throws Exception {
            mockMvc.perform(change(PASSWORD, NEW_PASSWORD).with(csrf())).andExpect(status().isUnauthorized());

            verify(associationRepository, never()).findByEmail(anyString());
        }
    }

    @Nested
    class Logout {

        @Test
        void endsTheSession() throws Exception {
            MockHttpSession session = new MockHttpSession();

            mockMvc.perform(post("/api/auth/logout").session(session).with(TestSecurity.asAssociation()))
                    .andExpect(status().isNoContent())
                    // The browser forgets the site's cookies, storage and cache (ASVS V14.3.1).
                    .andExpect(header().string("Clear-Site-Data", "\"cache\", \"cookies\", \"storage\""));

            assertThat(session.isInvalid()).isTrue();
        }

        @Test
        void needsTheCsrfToken() throws Exception {
            MockHttpSession session = new MockHttpSession();

            mockMvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isForbidden());

            assertThat(session.isInvalid()).isFalse();
        }
    }

    private static final class HttpSessionAssertions {

        /** Full access now: ROLE_ASSOCIATION instead of PASSWORD_CHANGE_REQUIRED. */
        static void assertAuthorities(MvcResult result) {
            SecurityContext context = (SecurityContext) result.getRequest().getSession()
                    .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            assertThat(context.getAuthentication().getAuthorities()).extracting("authority")
                    .contains(AssociationAccount.ROLE_ASSOCIATION)
                    .doesNotContain(AssociationAccount.PASSWORD_CHANGE_REQUIRED);
        }
    }
}
