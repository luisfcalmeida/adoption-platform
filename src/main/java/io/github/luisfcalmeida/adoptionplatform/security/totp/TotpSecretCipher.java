package io.github.luisfcalmeida.adoptionplatform.security.totp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts TOTP secrets for the database with AES-256-GCM. The key comes from {@code TOTP_ENCRYPTION_KEY}
 * (32 random bytes in Base64); without a valid key the app doesn't start. Each secret is bound to its
 * association's id (associated data), so it can't be copied to another row.
 * <p>
 * Stored format: Base64 of a 12-byte random nonce followed by the ciphertext and its 16-byte tag.
 */
@Component
public class TotpSecretCipher {

    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public TotpSecretCipher(@Value("${app.totp.encryption-key:}") String base64Key) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("TOTP_ENCRYPTION_KEY is not valid Base64");
        }
        if (keyBytes.length != KEY_BYTES) {
            throw new IllegalStateException("TOTP_ENCRYPTION_KEY must be " + KEY_BYTES
                    + " random bytes in Base64 (it is missing or has the wrong length)");
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    public String encrypt(byte[] secret, long associationId) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData(associationId));
            byte[] encrypted = cipher.doFinal(secret);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(NONCE_BYTES + encrypted.length)
                    .put(nonce).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt a TOTP secret", e);
        }
    }

    /** Fails if the value was changed, belongs to another association or was made with another key. */
    public byte[] decrypt(String stored, long associationId) {
        try {
            byte[] bytes = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, bytes, 0, NONCE_BYTES));
            cipher.updateAAD(associatedData(associationId));
            return cipher.doFinal(bytes, NONCE_BYTES, bytes.length - NONCE_BYTES);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Could not decrypt the TOTP secret of association " + associationId, e);
        }
    }

    private static byte[] associatedData(long associationId) {
        return ("association:" + associationId).getBytes(StandardCharsets.US_ASCII);
    }
}
