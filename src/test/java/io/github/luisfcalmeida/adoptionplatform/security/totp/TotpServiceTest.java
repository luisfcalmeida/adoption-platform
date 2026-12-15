package io.github.luisfcalmeida.adoptionplatform.security.totp;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TotpServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final long STEP = Totp.stepAt(NOW);

    private final AssociationRepository repository = mock(AssociationRepository.class);
    private final TotpSecretCipher cipher = new TotpSecretCipher(Base64.getEncoder().encodeToString(new byte[32]));
    private final TotpService service = new TotpService(repository, cipher, Clock.fixed(NOW, ZoneOffset.UTC), "Adoption Platform");
    private Association association;

    @BeforeEach
    void setUp() {
        association = new Association("Happy Paws", "contact@happypaws.example", "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 1L);
        when(repository.recordTotpStep(eq(1L), anyLong())).thenReturn(1);
    }

    private String codeFor(String base32Secret, long step) {
        byte[] secret = cipher.decrypt(association.getTotpSecretEncrypted(), 1L);
        assertThat(Totp.toBase32(secret)).isEqualTo(base32Secret);
        return Totp.codeAt(secret, step);
    }

    @Test
    void setupStoresTheSecretEncryptedAndGivesAnAuthenticatorUri() {
        TotpService.Setup setup = service.startSetup(association);

        assertThat(association.getTotpSecretEncrypted()).isNotBlank().doesNotContain(setup.secret());
        assertThat(association.isTotpConfirmed()).isFalse();
        assertThat(setup.otpauthUri()).isEqualTo("otpauth://totp/Adoption%20Platform:contact%40happypaws.example?secret="
                + setup.secret() + "&issuer=Adoption%20Platform&algorithm=SHA1&digits=6&period=30");
        verify(repository).save(association);
    }

    @Test
    void aRightCodeConfirmsTheSetupAndIsMarkedUsed() {
        TotpService.Setup setup = service.startSetup(association);

        assertThat(service.confirmSetup(association, codeFor(setup.secret(), STEP))).isTrue();

        assertThat(association.isTotpConfirmed()).isTrue();
        verify(repository).recordTotpStep(1L, STEP);
    }

    @Test
    void aWrongCodeDoesNotConfirmTheSetup() {
        TotpService.Setup setup = service.startSetup(association);
        String code = codeFor(setup.secret(), STEP);
        String wrong = code.equals("000000") ? "000001" : "000000";

        assertThat(service.confirmSetup(association, wrong)).isFalse();

        assertThat(association.isTotpConfirmed()).isFalse();
        verify(repository, never()).recordTotpStep(anyLong(), anyLong());
    }

    @Test
    void aCodeAlreadyUsedByAnotherRequestIsRefused() {
        TotpService.Setup setup = service.startSetup(association);
        association.confirmTotp();
        when(repository.recordTotpStep(1L, STEP)).thenReturn(0);

        assertThat(service.verify(association, codeFor(setup.secret(), STEP))).isFalse();
    }

    @Test
    void aSecondSetupIsRefusedOnceTotpIsConfirmed() {
        service.startSetup(association);
        association.confirmTotp();
        String stored = association.getTotpSecretEncrypted();

        assertThatThrownBy(() -> service.startSetup(association)).isInstanceOf(BusinessRuleException.class);
        assertThat(association.getTotpSecretEncrypted()).isEqualTo(stored);
    }

    @Test
    void restartingAnUnconfirmedSetupReplacesTheSecret() {
        String first = service.startSetup(association).secret();

        assertThat(service.startSetup(association).secret()).isNotEqualTo(first);
    }

    @Test
    void confirmingWithoutStartingIsRefused() {
        assertThatThrownBy(() -> service.confirmSetup(association, "123456")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void verifyingBeforeTheSetupIsRefused() {
        service.startSetup(association);

        assertThatThrownBy(() -> service.verify(association, "123456")).isInstanceOf(BusinessRuleException.class);
    }
}
