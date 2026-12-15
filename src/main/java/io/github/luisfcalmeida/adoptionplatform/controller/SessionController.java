package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.dto.EndedSessionsResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.ReauthenticationRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.SessionResponse;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.exception.FieldValidationException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import io.github.luisfcalmeida.adoptionplatform.security.AccountSessions;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordHashing;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * The logged-in association's own sessions (ASVS V7.5.2): see where it's logged in and end sessions,
 * after typing the password again. Needs a full login (password and TOTP).
 */
@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/auth/sessions")
public class SessionController {

    private static final Logger log = LoggerFactory.getLogger(SessionController.class);

    private final AccountSessions accountSessions;
    private final AssociationRepository associationRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final ClientIpResolver clientIpResolver;

    public SessionController(AccountSessions accountSessions, AssociationRepository associationRepository,
                             PasswordEncoder passwordEncoder, LoginAttemptLimiter loginAttemptLimiter,
                             ClientIpResolver clientIpResolver) {
        this.accountSessions = accountSessions;
        this.associationRepository = associationRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clientIpResolver = clientIpResolver;
    }

    @Operation(summary = "The association's active sessions: this one first, then the most recently used")
    @ApiResponse(responseCode = "200", description = "The sessions; `id` is a handle for ending one, not the session token")
    @GetMapping
    public List<SessionResponse> list(@AuthenticationPrincipal AssociationAccount account, HttpServletRequest request) {
        return accountSessions.list(account.getId(), AccountSessions.currentHandle(request)).stream().map(SessionResponse::from).toList();
    }

    @Operation(summary = "End one of the association's other sessions; needs the password again")
    @ApiResponse(responseCode = "204", description = "Session ended")
    @ApiResponse(responseCode = "400", description = "Password wrong")
    @ApiResponse(responseCode = "404", description = "No such session for this association (maybe already ended)")
    @ApiResponse(responseCode = "409", description = "That's the current session: use logout")
    @PostMapping("/{id}/end")
    public ResponseEntity<Void> end(@PathVariable String id, @Valid @RequestBody ReauthenticationRequest reauthentication,
                                    @AuthenticationPrincipal AssociationAccount account, HttpServletRequest request) {
        reauthenticate(account, reauthentication, request);
        AccountSessions.Info ended = accountSessions.end(account.getId(), id, AccountSessions.currentHandle(request))
                .orElseThrow(() -> new ResourceNotFoundException("No such active session for this association"));
        if (ended.current()) {
            throw new BusinessRuleException("This is the current session. Use logout to end it.");
        }
        log.info("Session ended by the account account={} client={}", account.getId(), clientIpResolver.resolve(request));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "End every session of the association except this one; needs the password again")
    @ApiResponse(responseCode = "200", description = "How many sessions were ended")
    @ApiResponse(responseCode = "400", description = "Password wrong")
    @PostMapping("/end-others")
    public EndedSessionsResponse endOthers(@Valid @RequestBody ReauthenticationRequest reauthentication,
                                           @AuthenticationPrincipal AssociationAccount account, HttpServletRequest request) {
        reauthenticate(account, reauthentication, request);
        int ended = accountSessions.endOthers(account.getId(), AccountSessions.currentHandle(request));
        log.info("Other sessions ended by the account ({}) account={} client={}", ended, account.getId(),
                clientIpResolver.resolve(request));
        return new EndedSessionsResponse(ended);
    }

    /** Guessing the password here counts as a login attempt. */
    private void reauthenticate(AssociationAccount account, ReauthenticationRequest reauthentication, HttpServletRequest request) {
        loginAttemptLimiter.check(account.getEmail());
        Association association = associationRepository.findById(account.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Association not found with id " + account.getId()));
        if (!PasswordHashing.matches(passwordEncoder, reauthentication.password(), association.getPasswordHash())) {
            log.info("Re-authentication failed (wrong password) account={} client={}", account.getId(),
                    clientIpResolver.resolve(request));
            throw new FieldValidationException(Map.of("password", "is incorrect"));
        }
    }
}
