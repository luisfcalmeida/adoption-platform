package io.github.luisfcalmeida.adoptionplatform.security;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class InitialPasswordsTest {

    @Test
    void hasTheRightLengthAndOnlyUnambiguousCharacters() {
        String password = InitialPasswords.generate();

        assertThat(password).hasSize(InitialPasswords.LENGTH);
        assertThat(password.chars()).allMatch(c -> InitialPasswords.ALPHABET.indexOf(c) >= 0);
        assertThat(password).doesNotContainAnyWhitespaces().doesNotContain("0", "O", "1", "l", "I");
    }

    @Test
    void hasAtLeast128BitsOfEntropy() {
        double bits = InitialPasswords.LENGTH * (Math.log(InitialPasswords.ALPHABET.length()) / Math.log(2));

        assertThat(bits).isGreaterThanOrEqualTo(128);
    }

    @Test
    void isDifferentEveryTime() {
        Set<String> passwords = new HashSet<>();
        IntStream.range(0, 1000).forEach(i -> passwords.add(InitialPasswords.generate()));

        assertThat(passwords).hasSize(1000);
    }

    @Test
    void fitsWithinBcryptsLimit() {
        assertThat(InitialPasswords.generate().getBytes()).hasSizeLessThanOrEqualTo(PasswordPolicy.MAX_BYTES);
    }
}
