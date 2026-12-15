package io.github.luisfcalmeida.adoptionplatform.operations;

import io.github.luisfcalmeida.adoptionplatform.security.AccountSessions;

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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What the operator tools share: the database connection ({@code DB_URL}, {@code DB_USERNAME} and
 * {@code DB_PASSWORD}, from environment variables or the local {@code .env} file), finding an association
 * by email after the operator types it again, and ending its sessions.
 * <p>
 * Deliberately plain JDBC: the tools don't start Spring, so they never run Flyway migrations.
 */
final class OperatorDatabase implements AutoCloseable {

    private static final String DEFAULT_DB_URL = "jdbc:postgresql://localhost:5432/adoption";
    private static final String DEFAULT_DB_USERNAME = "adoption";

    record Association(long id, String name, boolean enabled) {
    }

    final Connection connection;
    private final BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

    private OperatorDatabase(Connection connection) {
        this.connection = connection;
    }

    /** Connects and prints which database it is (without the URL's parameters, which may hold credentials). */
    static OperatorDatabase connect() throws IOException, SQLException {
        Map<String, String> settings = settings();
        String url = settings.getOrDefault("DB_URL", DEFAULT_DB_URL);
        Connection connection = DriverManager.getConnection(url,
                settings.getOrDefault("DB_USERNAME", DEFAULT_DB_USERNAME), settings.get("DB_PASSWORD"));
        connection.setAutoCommit(false);
        int query = url.indexOf('?');
        System.out.println("Database:    " + (query < 0 ? url : url.substring(0, query)));
        return new OperatorDatabase(connection);
    }

    /** The association with this email, after the operator typed the email again; exits otherwise. */
    Association confirmAssociation(String email, String action) throws SQLException, IOException {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        try (PreparedStatement find = connection.prepareStatement("SELECT id, name, enabled FROM association WHERE email = ?")) {
            find.setString(1, normalized);
            try (ResultSet row = find.executeQuery()) {
                if (!row.next()) {
                    System.err.println("No association with email " + normalized + ".");
                    System.exit(1);
                }
                Association association = new Association(row.getLong("id"), row.getString("name"), row.getBoolean("enabled"));
                System.out.println("Association: #" + association.id() + " " + association.name()
                        + (association.enabled() ? "" : " (disabled)"));
                confirm("Type the email again to " + action + ": ", normalized);
                return association;
            }
        }
    }

    /** Exits unless the operator types {@code expected}. */
    void confirm(String prompt, String expected) throws IOException {
        System.out.print(prompt);
        String typed = console.readLine();
        if (typed == null || !typed.trim().equalsIgnoreCase(expected)) {
            System.err.println("Cancelled: nothing changed.");
            System.exit(1);
        }
    }

    /** Ends every session of the association (ASVS V7.4.2, V7.4.5); returns how many. Part of the open transaction. */
    int endSessions(long associationId) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM spring_session WHERE principal_name = ?")) {
            delete.setString(1, AccountSessions.principalName(associationId));
            return delete.executeUpdate();
        }
    }

    @Override
    public void close() throws SQLException {
        connection.close();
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
}
