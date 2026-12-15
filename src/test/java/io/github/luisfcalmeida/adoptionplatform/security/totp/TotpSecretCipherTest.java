package io.github.luisfcalmeida.adoptionplatform.security.totp;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TotpSecretCipherTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String OTHER_KEY = Base64.getEncoder().encodeToString("another key of exactly 32 bytes!".getBytes());

    private final TotpSecretCipher cipher = new TotpSecretCipher(KEY);

    @Test
    void decryptsWhatItEncrypted() {
        byte[] secret = Totp.newSecret();

        assertThat(cipher.decrypt(cipher.encrypt(secret, 7), 7)).isEqualTo(secret);
    }

    @Test
    void theSameSecretEncryptsDifferentlyEachTime() {
        byte[] secret = Totp.newSecret();

        assertThat(cipher.encrypt(secret, 7)).isNotEqualTo(cipher.encrypt(secret, 7));
    }

    @Test
    void aSecretCopiedToAnotherAssociationDoesNotDecrypt() {
        String stored = cipher.encrypt(Totp.newSecret(), 7);

        assertThatThrownBy(() -> cipher.decrypt(stored, 8)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aChangedValueDoesNotDecrypt() {
        byte[] bytes = Base64.getDecoder().decode(cipher.encrypt(Totp.newSecret(), 7));
        bytes[bytes.length - 1] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(bytes), 7))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anotherKeyCannotDecrypt() {
        String stored = cipher.encrypt(Totp.newSecret(), 7);

        assertThatThrownBy(() -> new TotpSecretCipher(OTHER_KEY).decrypt(stored, 7)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theAppDoesNotStartWithoutAValidKey() {
        assertThatThrownBy(() -> new TotpSecretCipher("")).hasMessageContaining("missing or has the wrong length");
        assertThatThrownBy(() -> new TotpSecretCipher(Base64.getEncoder().encodeToString(new byte[16])))
                .hasMessageContaining("missing or has the wrong length");
        assertThatThrownBy(() -> new TotpSecretCipher("not base64!")).hasMessageContaining("not valid Base64");
    }
}
