package io.github.luisfcalmeida.adoptionplatform.security;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Decides whether a new password is acceptable (OWASP ASVS V6.2).
 * <ul>
 *   <li>Length only: 15 to 64 characters, no rules about symbols or digits. At most 72 bytes in UTF-8,
 *       because BCrypt ignores anything after that.</li>
 *   <li>Not a common or breached password (an offline list, so no outbound calls).</li>
 *   <li>No words tied to this platform or to the account itself (its name or email).</li>
 * </ul>
 * The password is checked exactly as typed: never trimmed or lowercased before hashing.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 15;
    public static final int MAX_LENGTH = 64;
    public static final int MAX_BYTES = 72;

    /** Words that make a password easy to guess on this platform. Documented in the README (ASVS V6.1.2). */
    public static final List<String> CONTEXT_WORDS =
            List.of("adoption", "adopt", "rescue", "shelter", "animal", "association", "platform", "password");

    /** Words of the account's name or email shorter than this aren't checked, to avoid absurd rejections. */
    private static final int MIN_PERSONAL_WORD_LENGTH = 4;

    private static final String COMMON_PASSWORDS_RESOURCE = "/security/common-passwords.txt";

    private final Set<String> commonPasswords;

    public PasswordPolicy() {
        this(loadCommonPasswords());
    }

    PasswordPolicy(Set<String> commonPasswords) {
        this.commonPasswords = Set.copyOf(commonPasswords);
    }

    /**
     * @param password      the new password, exactly as typed
     * @param personalWords the account's own name and email, which must not appear in the password
     * @return why the password is rejected; empty if it's acceptable
     */
    public List<String> check(String password, Collection<String> personalWords) {
        List<String> problems = new ArrayList<>();
        int length = password.codePointCount(0, password.length());

        if (length < MIN_LENGTH) {
            problems.add("must be at least " + MIN_LENGTH + " characters");
        }
        if (length > MAX_LENGTH) {
            problems.add("must be at most " + MAX_LENGTH + " characters");
        } else if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            problems.add("is too long: use fewer special characters (at most " + MAX_BYTES + " bytes)");
        }

        String lowercase = password.toLowerCase(Locale.ROOT);
        if (commonPasswords.contains(lowercase)) {
            problems.add("is too common: it appears in lists of breached passwords");
        }
        Stream.concat(CONTEXT_WORDS.stream(), personalWordsOf(personalWords))
                .filter(lowercase::contains)
                .findFirst()
                .ifPresent(word -> problems.add("must not contain '" + word + "'"));

        return problems;
    }

    int commonPasswordCount() {
        return commonPasswords.size();
    }

    /** Splits names and emails into words, e.g. "Happy Paws" and "info@happypaws.org" → happy, paws, info, happypaws. */
    private static Stream<String> personalWordsOf(Collection<String> values) {
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .flatMap(value -> Stream.of(value.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")))
                .filter(word -> word.length() >= MIN_PERSONAL_WORD_LENGTH);
    }

    private static Set<String> loadCommonPasswords() {
        InputStream stream = PasswordPolicy.class.getResourceAsStream(COMMON_PASSWORDS_RESOURCE);
        if (stream == null) {
            // Fail at startup rather than silently accepting breached passwords.
            throw new IllegalStateException("Missing " + COMMON_PASSWORDS_RESOURCE);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            Set<String> passwords = new HashSet<>();
            reader.lines()
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .forEach(passwords::add);
            return passwords;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
