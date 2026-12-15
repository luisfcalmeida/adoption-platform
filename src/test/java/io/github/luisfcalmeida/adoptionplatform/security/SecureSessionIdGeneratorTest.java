package io.github.luisfcalmeida.adoptionplatform.security;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SecureSessionIdGeneratorTest {

    private final SecureSessionIdGenerator generator = new SecureSessionIdGenerator();

    @Test
    void idsHaveAtLeast128RandomBitsAndFitTheSessionIdColumn() {
        String id = generator.generate();

        assertThat(SecureSessionIdGenerator.RANDOM_BYTES * 8).isGreaterThanOrEqualTo(128);
        assertThat(id).hasSize(36).matches("[A-Za-z0-9_-]{36}");
    }

    @Test
    void idsDontRepeat() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            ids.add(generator.generate());
        }

        assertThat(ids).hasSize(10_000);
    }
}
