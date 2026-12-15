package io.github.luisfcalmeida.adoptionplatform.operations;

import io.github.luisfcalmeida.adoptionplatform.security.InitialPasswords;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordHashing;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Operator tool: gives an association a new random initial password and removes its TOTP, so it sets up its
 * authenticator app again (ASVS V6.4.1, V6.4.3, V6.4.4). Used for new accounts, forgotten passwords and lost
 * devices. Before running it for an existing account, confirm the request really comes from the association
 * through a channel other than its email (README, "Association accounts").
 * <p>
 * Run it from your own machine: {@code ./gradlew resetPassword -Pemail=info@example.org}.
 * It connects with {@code DB_URL}, {@code DB_USERNAME} and {@code DB_PASSWORD} (environment variables, or the
 * local {@code .env} file), shows which database and association it found, and asks you to type the email again.
 * The new password is printed once and never stored in plain text. It expires after
 * {@link InitialPasswords#VALIDITY} and must be changed at the first login.
 * <p>
 * Deliberately plain JDBC: it doesn't start Spring, so it never runs Flyway migrations against the database.
 */
public final class ResetPasswordTool {

    private static final String DEFAULT_DB_URL = "jdbc:postgresql://localhost:5432/adoption";
    private static final String DEFAULT_DB_USERNAME = "adoption";

    private ResetPasswordTool() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        if (args.length != 1 || args[0].isBlank()) {
            System.err.println("Usage: ./gradlew resetPassword -Pemail=<association email>");
            System.exit(2);
        }
        String email = args[0].trim().toLowerCase(Locale.ROOT);
        Map<String, String> settings = settings();
        String url = settings.getOrDefault("DB_URL", DEFAULT_DB_URL);
        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

        try (Connection connection = DriverManager.getConnection(url,
                settings.getOrDefault("DB_USERNAME", DEFAULT_DB_USERNAME), settings.get("DB_PASSWORD"))) {
            connection.setAutoCommit(false);

            long id;
            String name;
            try (PreparedStatement find = connection.prepareStatement("SELECT id, name FROM association WHERE email = ?")) {
                find.setString(1, email);
                try (ResultSet row = find.executeQuery()) {
                    if (!row.next()) {
                        System.err.println("No association with email " + email + ".");
                        System.exit(1);
                    }
                    id = row.getLong("id");
                    name = row.getString("name");
                }
            }

            System.out.println("Database:    " + withoutParameters(url));
            System.out.println("Association: #" + id + " " + name);
            System.out.print("Type the email again to set a new initial password: ");
            String confirmation = console.readLine();
            if (confirmation == null || !confirmation.trim().equalsIgnoreCase(email)) {
                System.err.println("Cancelled: nothing changed.");
                System.exit(1);
            }

            String password = InitialPasswords.generate();
            Instant expiresAt = Instant.now().plus(InitialPasswords.VALIDITY);
            try (PreparedStatement update = connection.prepareStatement("""
                    UPDATE association
                    SET password_hash = ?, must_change_password = TRUE, password_expires_at = ?,
                        totp_secret_encrypted = NULL, totp_confirmed = FALSE, totp_last_used_step = NULL, updated_at = now()
                    WHERE id = ?""")) {
                update.setString(1, PasswordHashing.encoder().encode(password));
                update.setTimestamp(2, Timestamp.from(expiresAt));
                update.setLong(3, id);
                update.executeUpdate();
            }
            connection.commit();

            System.out.println();
            System.out.println("New initial password (shown only once): " + password);
            System.out.println("It expires at " + expiresAt + " and must be changed at the first login.");
            System.out.println("Its TOTP was removed: after changing the password, the association sets up its authenticator app again.");
            System.out.println("Send it to the association through a different channel than its email address.");
        }
    }

    /** Environment variables win; the local .env file fills in the rest (the same file the app reads). */
    private static Map<String, String> settings() throws IOException {
        Map<String, String> settings = new HashMap<>();
        Path dotEnv = Path.of(".env");
        if (Files.exists(dotEnv)) {
            for (String line : Files.readAllLines(dotEnv, StandardCharsets.UTF_8)) {
                int equals = line.indexOf('=');
                if (!line.startsWith("#") && equals > 0) {
                    settings.put(line.substring(0, equals).trim(), line.substring(equals + 1).trim());
                }
            }
        }
        for (String key : new String[]{"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
            String value = System.getenv(key);
            if (value != null && !value.isBlank()) {
                settings.put(key, value);
            }
        }
        return settings;
    }

    /** The JDBC URL without its query string, which may hold credentials. */
    private static String withoutParameters(String url) {
        int query = url.indexOf('?');
        return query < 0 ? url : url.substring(0, query);
    }
}
