package io.github.luisfcalmeida.adoptionplatform.security;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.random.RandomGenerator;

/**
 * Random initial passwords, set by the operator and changed by the association at its first login (ASVS V6.4.1).
 * 24 characters from a 54-character alphabet without look-alikes (0/O, 1/l/I): about 138 bits of entropy.
 */
public final class InitialPasswords {

    public static final int LENGTH = 24;
    public static final Duration VALIDITY = Duration.ofHours(24);
    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private InitialPasswords() {
    }

    public static String generate() {
        return generate(SECURE_RANDOM);
    }

    static String generate(RandomGenerator random) {
        StringBuilder password = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            password.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return password.toString();
    }
}
