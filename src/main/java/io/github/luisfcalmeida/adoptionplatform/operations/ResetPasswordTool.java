package io.github.luisfcalmeida.adoptionplatform.operations;

import io.github.luisfcalmeida.adoptionplatform.security.InitialPasswords;
import io.github.luisfcalmeida.adoptionplatform.security.PasswordHashing;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

/**
 * Operator tool: gives an association a new random initial password, removes its TOTP (so it sets up its
 * authenticator app again) and ends its sessions (ASVS V6.4.1, V6.4.3, V6.4.4, V7.4.2). Used for new accounts,
 * forgotten passwords and lost devices. Before running it for an existing account, confirm the request really
 * comes from the association through a channel other than its email (README, "Association accounts").
 * <p>
 * Run it from your own machine: {@code ./gradlew resetPassword -Pemail=info@example.org}. It shows which
 * database and association it found and asks you to type the email again (see {@link OperatorDatabase}).
 * The new password is printed once and never stored in plain text. It expires after
 * {@link InitialPasswords#VALIDITY} and must be changed at the first login.
 */
public final class ResetPasswordTool {

    private ResetPasswordTool() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        if (args.length != 1 || args[0].isBlank()) {
            System.err.println("Usage: ./gradlew resetPassword -Pemail=<association email>");
            System.exit(2);
        }
        try (OperatorDatabase database = OperatorDatabase.connect()) {
            OperatorDatabase.Association association = database.confirmAssociation(args[0], "set a new initial password");

            String password = InitialPasswords.generate();
            Instant expiresAt = Instant.now().plus(InitialPasswords.VALIDITY);
            try (PreparedStatement update = database.connection.prepareStatement("""
                    UPDATE association
                    SET password_hash = ?, must_change_password = TRUE, password_expires_at = ?,
                        totp_secret_encrypted = NULL, totp_confirmed = FALSE, totp_last_used_step = NULL, updated_at = now()
                    WHERE id = ?""")) {
                update.setString(1, PasswordHashing.encoder().encode(password));
                update.setTimestamp(2, Timestamp.from(expiresAt));
                update.setLong(3, association.id());
                update.executeUpdate();
            }
            int ended = database.endSessions(association.id());
            database.connection.commit();

            System.out.println();
            System.out.println("New initial password (shown only once): " + password);
            System.out.println("It expires at " + expiresAt + " and must be changed at the first login.");
            System.out.println("Its TOTP was removed: after changing the password, the association sets up its authenticator app again.");
            System.out.println("Sessions ended: " + ended + ".");
            if (!association.enabled()) {
                System.out.println("The account is disabled: it can't log in until you run enableAccount.");
            }
            System.out.println("Send it to the association through a different channel than its email address.");
        }
    }
}
