package io.github.luisfcalmeida.adoptionplatform.security;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyTest {

    private static final List<String> NO_PERSONAL_WORDS = List.of();

    private final PasswordPolicy policy = new PasswordPolicy(Set.of("correcthorsebatterystaple"));

    @Nested
    class Length {

        @Test
        void acceptsFifteenCharacters() {
            assertThat(policy.check("violet-kettle-9", NO_PERSONAL_WORDS)).isEmpty();
        }

        @Test
        void rejectsFourteenCharacters() {
            assertThat(policy.check("violet-kettle9", NO_PERSONAL_WORDS))
                    .containsExactly("must be at least 15 characters");
        }

        @Test
        void acceptsSixtyFourCharacters() {
            assertThat(policy.check("k".repeat(64), NO_PERSONAL_WORDS)).isEmpty();
        }

        @Test
        void rejectsSixtyFiveCharacters() {
            assertThat(policy.check("k".repeat(65), NO_PERSONAL_WORDS))
                    .containsExactly("must be at most 64 characters");
        }

        @Test
        void countsCharactersNotBytes() {
            // 15 characters, 30 bytes in UTF-8.
            assertThat(policy.check("ççççççççççççççç", NO_PERSONAL_WORDS)).isEmpty();
        }

        @Test
        void rejectsPasswordsOverBcryptsSeventyTwoBytes() {
            // 40 characters but 80 bytes: BCrypt would silently ignore the end.
            assertThat(policy.check("ç".repeat(40), NO_PERSONAL_WORDS))
                    .containsExactly("is too long: use fewer special characters (at most 72 bytes)");
        }
    }

    @Test
    void noCompositionRules() {
        assertThat(policy.check("lowercase only and spaces", NO_PERSONAL_WORDS)).isEmpty();
    }

    @Test
    void rejectsCommonPasswordsWhateverTheCase() {
        assertThat(policy.check("CorrectHorseBatteryStaple", NO_PERSONAL_WORDS))
                .containsExactly("is too common: it appears in lists of breached passwords");
    }

    @ParameterizedTest
    @ValueSource(strings = {"i-love-adoption-2026", "RESCUE-the-kittens!", "my animal friends 99"})
    void rejectsWordsTiedToThePlatform(String password) {
        assertThat(policy.check(password, NO_PERSONAL_WORDS)).singleElement().asString().startsWith("must not contain");
    }

    @Test
    void rejectsTheAccountsOwnNameAndEmail() {
        List<String> personal = List.of("Happy Paws", "info@happypaws.example");

        assertThat(policy.check("my-dog-is-happy-today", personal)).containsExactly("must not contain 'happy'");
        assertThat(policy.check("visit happypaws forever", personal)).containsExactly("must not contain 'happy'");
        // Short fragments like "info" are 4 letters and still checked; 3-letter ones ("paw") are not.
        assertThat(policy.check("a paw print on the floor", personal)).isEmpty();
    }

    @Test
    void checksThePasswordExactlyAsTyped() {
        // Leading and trailing spaces count: they're part of the password, not trimmed away.
        assertThat(policy.check("  short-pass  ", NO_PERSONAL_WORDS)).containsExactly("must be at least 15 characters");
        assertThat(policy.check("   short-pass   ", NO_PERSONAL_WORDS)).isEmpty();
    }

    @Test
    void bundledListIsLoaded() {
        PasswordPolicy realPolicy = new PasswordPolicy();

        assertThat(realPolicy.commonPasswordCount()).isGreaterThan(10_000);
        assertThat(realPolicy.check("1234567890123456", NO_PERSONAL_WORDS)).isNotEmpty();
    }
}
