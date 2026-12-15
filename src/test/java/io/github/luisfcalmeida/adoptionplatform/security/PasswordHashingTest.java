package io.github.luisfcalmeida.adoptionplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordHashingTest {

    private final PasswordEncoder encoder = PasswordHashing.encoder();

    @Test
    void storesBcryptWithCost12AndItsAlgorithmPrefix() {
        assertThat(encoder.encode("violet-kettle-9-river")).startsWith("{bcrypt}$2a$12$");
    }

    @Test
    void samePasswordGetsADifferentHashEachTime() {
        assertThat(encoder.encode("violet-kettle-9-river")).isNotEqualTo(encoder.encode("violet-kettle-9-river"));
    }

    @Test
    void matchesOnlyTheExactPassword() {
        String hash = encoder.encode("Violet-kettle-9-river");

        assertThat(encoder.matches("Violet-kettle-9-river", hash)).isTrue();
        assertThat(encoder.matches("violet-kettle-9-river", hash)).isFalse();
        assertThat(encoder.matches("Violet-kettle-9-river ", hash)).isFalse();
    }

    @Test
    void handlesTheLongestAllowedPassword() {
        String longest = "x".repeat(PasswordPolicy.MAX_LENGTH);
        String hash = encoder.encode(longest);

        assertThat(encoder.matches(longest, hash)).isTrue();
        assertThat(encoder.matches("x".repeat(PasswordPolicy.MAX_LENGTH - 1), hash)).isFalse();
    }
}
