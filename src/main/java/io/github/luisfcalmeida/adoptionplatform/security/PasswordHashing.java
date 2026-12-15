package io.github.luisfcalmeida.adoptionplatform.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * How passwords are hashed. Shared by the app and the operator's {@code resetPassword} tool, so both
 * produce the same format.
 * <p>
 * BCrypt with cost 12, wrapped in a {@link DelegatingPasswordEncoder}: each stored hash starts with its
 * algorithm ({@code {bcrypt}...}), so a stronger algorithm can be added later without breaking existing hashes.
 * BCrypt only uses the first 72 bytes of a password; {@link PasswordPolicy} keeps passwords within that.
 */
public final class PasswordHashing {

    public static final int BCRYPT_COST = 12;
    private static final String BCRYPT = "bcrypt";

    private PasswordHashing() {
    }

    /** BCrypt only reads 72 bytes; a longer password can't be a valid one (PasswordPolicy never allows it). */
    public static final int MAX_PASSWORD_BYTES = 72;

    public static PasswordEncoder encoder() {
        return new DelegatingPasswordEncoder(BCRYPT, Map.of(BCRYPT, new BCryptPasswordEncoder(BCRYPT_COST)));
    }

    /** False for a password too long to be valid (without hashing it) or an account without a password. */
    public static boolean matches(PasswordEncoder encoder, String password, String hash) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES
                && hash != null && encoder.matches(password, hash);
    }
}
