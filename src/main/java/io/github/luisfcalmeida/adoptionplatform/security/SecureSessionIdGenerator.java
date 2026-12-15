package io.github.luisfcalmeida.adoptionplatform.security;

import org.springframework.session.SessionIdGenerator;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Session ids with 216 random bits (ASVS V7.2.3 asks for at least 128). Spring Session's default is a random
 * UUID, which has only 122. 27 bytes in Base64url are exactly 36 characters, the size of the
 * {@code SPRING_SESSION.SESSION_ID} column. Spring Session picks this bean up for new and changed session ids.
 */
@Component
public class SecureSessionIdGenerator implements SessionIdGenerator {

    static final int RANDOM_BYTES = 27;

    private final SecureRandom random = new SecureRandom();

    @Override
    public String generate() {
        byte[] bytes = new byte[RANDOM_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
