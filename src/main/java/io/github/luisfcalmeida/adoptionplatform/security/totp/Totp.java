package io.github.luisfcalmeida.adoptionplatform.security.totp;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;

/**
 * Time-based one-time passwords (RFC 6238) as every authenticator app makes them: HMAC-SHA1, 6 digits,
 * 30-second steps (ASVS V6.5.5). Written here rather than pulled from a library: it's a few lines on top of
 * the JDK's HMAC, checked against the RFC's test vectors.
 * <p>
 * HMAC-SHA1 is "legacy" in ASVS 5.0 (appendix C), kept on purpose for compatibility: it's the RFC 6238 default
 * and the only algorithm every authenticator app supports with a typed-in key. As an HMAC with a 160-bit key it
 * still gives more than 128 bits of security; SHA-1's known weakness is collisions, which HMAC doesn't rely on.
 */
public final class Totp {

    public static final int DIGITS = 6;
    public static final long STEP_SECONDS = 30;
    /** 160 bits, the size RFC 4226 recommends for HMAC-SHA1 (ASVS V6.5.3: from SecureRandom). */
    public static final int SECRET_BYTES = 20;
    /**
     * The code of the previous step is still accepted, for a code that changed while it was being typed: a code
     * works for at most 60 seconds. Codes of a future step are refused.
     */
    static final int ACCEPTED_PAST_STEPS = 1;

    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {
    }

    public static byte[] newSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        RANDOM.nextBytes(secret);
        return secret;
    }

    public static String toBase32(byte[] secret) {
        return Base32.encode(secret);
    }

    public static long stepAt(Instant time) {
        return Math.floorDiv(time.getEpochSecond(), STEP_SECONDS);
    }

    /**
     * The step whose code matches, if it's the current or the previous step and later than {@code lastUsedStep}
     * (so each code works once, ASVS V6.5.1). Empty if the code is wrong, too old or already used.
     */
    public static OptionalLong matchingStep(byte[] secret, String code, Instant now, Long lastUsedStep) {
        if (code == null || code.length() != DIGITS || !code.chars().allMatch(Character::isDigit)) {
            return OptionalLong.empty();
        }
        long current = stepAt(now);
        OptionalLong match = OptionalLong.empty();
        // Every candidate step is checked, whatever matches first, so the time taken doesn't depend on the code.
        for (long step = current - ACCEPTED_PAST_STEPS; step <= current; step++) {
            boolean equal = MessageDigest.isEqual(codeAt(secret, step).getBytes(), code.getBytes());
            if (equal && (lastUsedStep == null || step > lastUsedStep) && match.isEmpty()) {
                match = OptionalLong.of(step);
            }
        }
        return match;
    }

    /** The code for one step: RFC 4226 dynamic truncation of HMAC-SHA1(secret, step). */
    static String codeAt(byte[] secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(java.nio.ByteBuffer.allocate(Long.BYTES).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24) | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8) | (hash[offset + 3] & 0xFF);
            return String.format("%0" + DIGITS + "d", binary % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 is required by every Java runtime", e);
        }
    }
}
