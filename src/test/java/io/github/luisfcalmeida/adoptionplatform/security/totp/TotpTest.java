package io.github.luisfcalmeida.adoptionplatform.security.totp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TotpTest {

    /** The SHA-1 secret of RFC 6238, appendix B. */
    private static final byte[] RFC_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    /** RFC 6238 appendix B (SHA-1), last 6 of the 8 digits. */
    @ParameterizedTest
    @CsvSource({"59, 287082", "1111111109, 081804", "1111111111, 050471", "1234567890, 005924",
            "2000000000, 279037", "20000000000, 353130"})
    void matchesTheRfcTestVectors(long epochSeconds, String code) {
        Instant time = Instant.ofEpochSecond(epochSeconds);

        assertThat(Totp.codeAt(RFC_SECRET, Totp.stepAt(time))).isEqualTo(code);
        assertThat(Totp.matchingStep(RFC_SECRET, code, time, null)).hasValue(Totp.stepAt(time));
    }

    @Test
    void stepsAre30Seconds() {
        assertThat(Totp.stepAt(Instant.ofEpochSecond(29))).isZero();
        assertThat(Totp.stepAt(Instant.ofEpochSecond(30))).isEqualTo(1);
    }

    @Test
    void acceptsTheCurrentAndThePreviousStepOnly() {
        Instant now = Instant.ofEpochSecond(1_234_567_890);
        long step = Totp.stepAt(now);

        assertThat(Totp.matchingStep(RFC_SECRET, Totp.codeAt(RFC_SECRET, step), now, null)).hasValue(step);
        assertThat(Totp.matchingStep(RFC_SECRET, Totp.codeAt(RFC_SECRET, step - 1), now, null)).hasValue(step - 1);
        assertThat(Totp.matchingStep(RFC_SECRET, Totp.codeAt(RFC_SECRET, step - 2), now, null)).as("older than 60 s").isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, Totp.codeAt(RFC_SECRET, step + 1), now, null)).as("a future step").isEmpty();
    }

    @Test
    void aCodeWorksForAtMost60Seconds() {
        long step = 41_152_263;
        String code = Totp.codeAt(RFC_SECRET, step);
        Instant start = Instant.ofEpochSecond(step * Totp.STEP_SECONDS);

        assertThat(Totp.matchingStep(RFC_SECRET, code, start.minusSeconds(1), null)).isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, code, start, null)).hasValue(step);
        assertThat(Totp.matchingStep(RFC_SECRET, code, start.plusSeconds(59), null)).hasValue(step);
        assertThat(Totp.matchingStep(RFC_SECRET, code, start.plusSeconds(60), null)).isEmpty();
    }

    @Test
    void aCodeIsRefusedOnceItsStepOrALaterOneWasUsed() {
        Instant now = Instant.ofEpochSecond(1_234_567_890);
        long step = Totp.stepAt(now);
        String code = Totp.codeAt(RFC_SECRET, step);

        assertThat(Totp.matchingStep(RFC_SECRET, code, now, step - 1)).hasValue(step);
        assertThat(Totp.matchingStep(RFC_SECRET, code, now, step)).isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, code, now, step + 1)).isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, Totp.codeAt(RFC_SECRET, step - 1), now, step - 1))
                .as("an older code doesn't work after it was used").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "12345", "1234567", "12345a", " 12345", "１２３４５６"})
    void refusesAnythingButSixDigits(String code) {
        assertThat(Totp.matchingStep(RFC_SECRET, code, Instant.ofEpochSecond(59), null)).isEmpty();
    }

    @Test
    void refusesNull() {
        assertThat(Totp.matchingStep(RFC_SECRET, null, Instant.ofEpochSecond(59), null)).isEmpty();
    }

    @Test
    void newSecretsAre160RandomBits() {
        Set<String> secrets = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            byte[] secret = Totp.newSecret();
            assertThat(secret).hasSize(20);
            secrets.add(Totp.toBase32(secret));
        }
        assertThat(secrets).hasSize(100);
        assertThat(secrets.iterator().next()).hasSize(32).matches("[A-Z2-7]+");
    }

    /** RFC 4648 section 10. */
    @ParameterizedTest
    @CsvSource({"f, MY", "fo, MZXQ", "foo, MZXW6", "foob, MZXW6YQ", "fooba, MZXW6YTB", "foobar, MZXW6YTBOI"})
    void base32MatchesTheRfcTestVectors(String input, String expected) {
        assertThat(Base32.encode(input.getBytes(StandardCharsets.US_ASCII))).isEqualTo(expected);
    }
}
