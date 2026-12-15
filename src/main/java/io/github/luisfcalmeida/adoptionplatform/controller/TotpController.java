package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import io.github.luisfcalmeida.adoptionplatform.config.LoginAttemptLimiter;
import io.github.luisfcalmeida.adoptionplatform.dto.TotpCodeRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.TotpSetupResponse;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.FieldValidationException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.security.LoginSessions;
import io.github.luisfcalmeida.adoptionplatform.security.totp.TotpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * The second login factor (ASVS V6.3.3): every association sets up an authenticator app once, then enters
 * a 6-digit code after its password at every login. A lost device goes through the operator's reset.
 * Codes have their own per-account limit (LoginAttemptLimiter).
 */
@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/auth/totp")
public class TotpController {

    private static final Logger log = LoggerFactory.getLogger(TotpController.class);
    private static final Map<String, String> WRONG_CODE = Map.of("code", "is incorrect, expired or already used");

    private final TotpService totpService;
    private final AssociationRepository associationRepository;
    private final LoginSessions loginSessions;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final ClientIpResolver clientIpResolver;

    public TotpController(TotpService totpService, AssociationRepository associationRepository, LoginSessions loginSessions,
                          LoginAttemptLimiter loginAttemptLimiter, ClientIpResolver clientIpResolver) {
        this.totpService = totpService;
        this.associationRepository = associationRepository;
        this.loginSessions = loginSessions;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clientIpResolver = clientIpResolver;
    }

    @Operation(summary = "Enter the code from the authenticator app after logging in with the password")
    @ApiResponse(responseCode = "204", description = "Code accepted: the session has full access, under a new id")
    @ApiResponse(responseCode = "400", description = "Code wrong, expired or already used")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token")
    @ApiResponse(responseCode = "409", description = "TOTP isn't set up yet")
    @PostMapping
    public ResponseEntity<Void> verify(@Valid @RequestBody TotpCodeRequest request, @AuthenticationPrincipal AssociationAccount account,
                                       HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        loginAttemptLimiter.checkCode(account.getEmail());
        Association association = findAssociation(account);
        if (!totpService.verify(association, request.code())) {
            log.info("TOTP code refused account={} client={}", account.getId(), clientIpResolver.resolve(httpRequest));
            throw new FieldValidationException(WRONG_CODE);
        }
        loginSessions.refresh(association, AssociationAccount.FACTOR_TOTP, httpRequest, httpResponse);
        log.info("TOTP code accepted account={} client={}", account.getId(), clientIpResolver.resolve(httpRequest));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Start setting up the authenticator app: returns a new secret (only while TOTP isn't set up)")
    @ApiResponse(responseCode = "200", description = "The secret and an otpauth:// URI for a QR code; shown only this once")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or the initial password must be changed first")
    @ApiResponse(responseCode = "409", description = "TOTP is already set up (a new device needs the operator's reset)")
    @PostMapping("/setup")
    public TotpSetupResponse startSetup(@AuthenticationPrincipal AssociationAccount account, HttpServletRequest httpRequest) {
        TotpService.Setup setup = totpService.startSetup(findAssociation(account));
        log.info("TOTP setup started account={} client={}", account.getId(), clientIpResolver.resolve(httpRequest));
        return new TotpSetupResponse(setup.secret(), setup.otpauthUri());
    }

    @Operation(summary = "Finish the setup with a first code from the app; TOTP is then required at every login")
    @ApiResponse(responseCode = "204", description = "TOTP set up: the session has full access, under a new id")
    @ApiResponse(responseCode = "400", description = "Code wrong, expired or already used")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or the initial password must be changed first")
    @ApiResponse(responseCode = "409", description = "No setup started, or TOTP is already set up")
    @PostMapping("/setup/confirm")
    public ResponseEntity<Void> confirmSetup(@Valid @RequestBody TotpCodeRequest request, @AuthenticationPrincipal AssociationAccount account,
                                             HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        loginAttemptLimiter.checkCode(account.getEmail());
        Association association = findAssociation(account);
        if (!totpService.confirmSetup(association, request.code())) {
            log.info("TOTP setup code refused account={} client={}", account.getId(), clientIpResolver.resolve(httpRequest));
            throw new FieldValidationException(WRONG_CODE);
        }
        loginSessions.refresh(association, AssociationAccount.FACTOR_TOTP, httpRequest, httpResponse);
        log.info("TOTP set up account={} client={}", account.getId(), clientIpResolver.resolve(httpRequest));
        return ResponseEntity.noContent().build();
    }

    private Association findAssociation(AssociationAccount account) {
        return associationRepository.findById(account.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Association not found with id " + account.getId()));
    }
}
