package io.github.luisfcalmeida.adoptionplatform.security.totp;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.OptionalLong;

/** Setting up and checking the second factor. Secrets are only ever held decrypted in memory, briefly. */
@Service
public class TotpService {

    /** What the association types or scans into its authenticator app. Shown once, at setup. */
    public record Setup(String secret, String otpauthUri) {
    }

    private final AssociationRepository associationRepository;
    private final TotpSecretCipher cipher;
    private final Clock clock;
    private final String issuer;

    public TotpService(AssociationRepository associationRepository, TotpSecretCipher cipher, Clock clock,
                       @Value("${app.totp.issuer:Adoption Platform}") String issuer) {
        this.associationRepository = associationRepository;
        this.cipher = cipher;
        this.clock = clock;
        this.issuer = issuer;
    }

    /** A new secret, not active until confirmed with a code. Starting again replaces an unconfirmed one. */
    public Setup startSetup(Association association) {
        if (association.isTotpConfirmed()) {
            throw new BusinessRuleException("TOTP is already set up. To move it to another device, ask the operator for a reset.");
        }
        byte[] secret = Totp.newSecret();
        association.startTotpEnrolment(cipher.encrypt(secret, association.getId()));
        associationRepository.save(association);
        String base32 = Totp.toBase32(secret);
        return new Setup(base32, otpauthUri(association.getEmail(), base32));
    }

    /** True if the code matches the pending secret; TOTP is then active. */
    public boolean confirmSetup(Association association, String code) {
        if (association.isTotpConfirmed()) {
            throw new BusinessRuleException("TOTP is already set up.");
        }
        if (association.getTotpSecretEncrypted() == null) {
            throw new BusinessRuleException("Start the TOTP setup first.");
        }
        if (!acceptCode(association, code)) {
            return false;
        }
        association.confirmTotp();
        associationRepository.save(association);
        return true;
    }

    /** True if the code is right and wasn't used before. */
    public boolean verify(Association association, String code) {
        if (!association.isTotpConfirmed()) {
            throw new BusinessRuleException("TOTP is not set up yet.");
        }
        return acceptCode(association, code);
    }

    private boolean acceptCode(Association association, String code) {
        byte[] secret = cipher.decrypt(association.getTotpSecretEncrypted(), association.getId());
        OptionalLong step = Totp.matchingStep(secret, code, clock.instant(), association.getTotpLastUsedStep());
        java.util.Arrays.fill(secret, (byte) 0);
        // The database has the final say: another request may have used this code a moment ago.
        return step.isPresent() && associationRepository.recordTotpStep(association.getId(), step.getAsLong()) == 1;
    }

    private String otpauthUri(String email, String base32Secret) {
        String label = encode(issuer) + ":" + encode(email);
        return "otpauth://totp/" + label + "?secret=" + base32Secret + "&issuer=" + encode(issuer)
                + "&algorithm=SHA1&digits=" + Totp.DIGITS + "&period=" + Totp.STEP_SECONDS;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
