package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.dto.AccountResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.ChangePasswordRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.LoginRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.FieldValidationException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import io.github.luisfcalmeida.adoptionplatform.security.AbsoluteSessionTimeoutFilter;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordPolicy;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Login for associations: the only way to authenticate (ASVS V6.3.4). Sessions are server-side; the browser only
 * holds the {@code __Host-SESSION} cookie. Every POST needs the CSRF token (get it from {@code GET /api/auth/csrf}).
 * Logout is handled by Spring Security at {@code POST /api/auth/logout}.
 */
@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /** BCrypt only reads 72 bytes; a longer password can't be a valid one (PasswordPolicy never allows it). */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final SecurityContextHolderStrategy securityContextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final AssociationRepository associationRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final ClientIpResolver clientIpResolver;
    private final Clock clock;

    public AuthController(AuthenticationManager authenticationManager, SessionAuthenticationStrategy sessionAuthenticationStrategy,
                          SecurityContextRepository securityContextRepository, AssociationRepository associationRepository,
                          PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy, LoginAttemptLimiter loginAttemptLimiter,
                          ClientIpResolver clientIpResolver, Clock clock) {
        this.authenticationManager = authenticationManager;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
        this.associationRepository = associationRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
    }

    @Operation(summary = "Get a CSRF token: sets the __Host-XSRF-TOKEN cookie; send its value in the X-XSRF-TOKEN header on every POST, PUT, PATCH and DELETE")
    @ApiResponse(responseCode = "204", description = "Cookie set")
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken(); // loading the token is what writes the cookie
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Log in with email and password; starts a session (__Host-SESSION cookie)")
    @ApiResponse(responseCode = "200", description = "Logged in. If `mustChangePassword` is true, only /me, /password and /logout work until the password is changed")
    @ApiResponse(responseCode = "400", description = "Email or password missing or malformed")
    @ApiResponse(responseCode = "401", description = "Invalid email or password (the same answer whether or not the email exists), or an expired initial password")
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token")
    @PostMapping("/login")
    public AccountResponse login(@Valid @RequestBody LoginRequest login, HttpServletRequest request, HttpServletResponse response) {
        String email = login.email().toLowerCase(Locale.ROOT);
        loginAttemptLimiter.check(email);

        Authentication authentication;
        try {
            if (login.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
                throw new BadCredentialsException("Password longer than any valid password");
            }
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, login.password()));
        } catch (AuthenticationException e) {
            log.info("Login failed ({}) account={} client={}", failureReason(e), accountIdFor(email), clientIpResolver.resolve(request));
            throw e;
        }

        startSession(authentication, request, response);
        request.getSession().setAttribute(AbsoluteSessionTimeoutFilter.LOGGED_IN_AT, clock.instant());

        AssociationAccount account = (AssociationAccount) authentication.getPrincipal();
        log.info("Login succeeded account={} client={}", account.getId(), clientIpResolver.resolve(request));
        return AccountResponse.from(findAssociation(account));
    }

    @Operation(summary = "The logged-in association")
    @ApiResponse(responseCode = "200", description = "The association")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @GetMapping("/me")
    public AccountResponse me(@AuthenticationPrincipal AssociationAccount account) {
        return AccountResponse.from(findAssociation(account));
    }

    @Operation(summary = "Change the password: needs the current one; the new one must follow the password rules")
    @ApiResponse(responseCode = "204", description = "Password changed; the session gets a new id")
    @ApiResponse(responseCode = "400", description = "Current password wrong, or the new one breaks a rule; `errors` says which")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token")
    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest change,
                                               @AuthenticationPrincipal AssociationAccount account,
                                               HttpServletRequest request, HttpServletResponse response) {
        // Guessing the current password through this endpoint counts as a login attempt.
        loginAttemptLimiter.check(account.getEmail());
        Association association = findAssociation(account);

        if (!passwordMatches(change.currentPassword(), association.getPasswordHash())) {
            log.info("Password change refused (wrong current password) account={} client={}",
                    account.getId(), clientIpResolver.resolve(request));
            throw new FieldValidationException(Map.of("currentPassword", "is incorrect"));
        }
        List<String> problems = new ArrayList<>(passwordPolicy.check(change.newPassword(),
                List.of(association.getName(), association.getEmail())));
        if (change.newPassword().equals(change.currentPassword())) {
            problems.add("must be different from the current password");
        }
        if (!problems.isEmpty()) {
            throw new FieldValidationException(Map.of("newPassword", String.join("; ", problems)));
        }

        association.changePassword(passwordEncoder.encode(change.newPassword()));
        associationRepository.save(association);

        // The session now gets full access (no more PASSWORD_CHANGE_REQUIRED), under a new session id.
        AssociationAccount updated = AssociationAccount.from(association, clock.instant());
        updated.eraseCredentials();
        Authentication current = securityContextHolder.getContext().getAuthentication();
        List<GrantedAuthority> authorities = Stream.concat(
                        current.getAuthorities().stream()
                                .filter(authority -> !AssociationAccount.PASSWORD_CHANGE_REQUIRED.equals(authority.getAuthority())),
                        Stream.of(new SimpleGrantedAuthority(AssociationAccount.ROLE_ASSOCIATION)))
                .distinct()
                .map(GrantedAuthority.class::cast)
                .toList();
        startSession(UsernamePasswordAuthenticationToken.authenticated(updated, null, authorities), request, response);

        log.info("Password changed account={} client={}", account.getId(), clientIpResolver.resolve(request));
        return ResponseEntity.noContent().build();
    }

    /** New session id and CSRF token, then the login is stored in the session (Spring Security doesn't do it by itself). */
    private void startSession(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        SecurityContext context = securityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        securityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    private Association findAssociation(AssociationAccount account) {
        return associationRepository.findById(account.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Association not found with id " + account.getId()));
    }

    private boolean passwordMatches(String password, String hash) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES
                && hash != null && passwordEncoder.matches(password, hash);
    }

    /** For the log only: which account was targeted (never the email itself, which may be a mistyped password). */
    private String accountIdFor(String email) {
        return associationRepository.findByEmail(email).map(association -> association.getId().toString()).orElse("unknown");
    }

    private static String failureReason(AuthenticationException e) {
        if (e instanceof CredentialsExpiredException) {
            return "initial password expired";
        }
        if (e instanceof DisabledException) {
            return "account disabled";
        }
        return "bad credentials";
    }
}
