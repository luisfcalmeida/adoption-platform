package io.github.luisfcalmeida.adoptionplatform.operations;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Operator tool for account access (ASVS V7.4.2, V7.4.5). Run from your own machine, like resetPassword:
 * <ul>
 *   <li>{@code ./gradlew endSessions -Pemail=...}: logs the association out everywhere.</li>
 *   <li>{@code ./gradlew endSessions -Pall=true}: logs every association out (e.g. after a suspected leak
 *       or before rotating a key).</li>
 *   <li>{@code ./gradlew disableAccount -Pemail=...}: the association can't log in any more, and its sessions end.</li>
 *   <li>{@code ./gradlew enableAccount -Pemail=...}: undoes that.</li>
 * </ul>
 * Each one shows the database and the association and asks to type the email (or {@code all}) again.
 */
public final class AccountTool {

    private AccountTool() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        if (args.length != 2 || args[1].isBlank()) {
            System.err.println("Usage: ./gradlew endSessions|disableAccount|enableAccount -Pemail=<association email>, or endSessions -Pall=true");
            System.exit(2);
        }
        String command = args[0];
        String target = args[1];
        try (OperatorDatabase database = OperatorDatabase.connect()) {
            switch (command) {
                case "end-sessions" -> {
                    if (target.equals("--all")) {
                        endAllSessions(database);
                    } else {
                        OperatorDatabase.Association association = database.confirmAssociation(target, "end its sessions");
                        int ended = database.endSessions(association.id());
                        database.connection.commit();
                        System.out.println("Sessions ended: " + ended + ".");
                    }
                }
                case "disable" -> {
                    OperatorDatabase.Association association = database.confirmAssociation(target, "disable it");
                    setEnabled(database, association.id(), false);
                    int ended = database.endSessions(association.id());
                    database.connection.commit();
                    System.out.println("Disabled: it can't log in. Sessions ended: " + ended + ".");
                }
                case "enable" -> {
                    OperatorDatabase.Association association = database.confirmAssociation(target, "enable it");
                    setEnabled(database, association.id(), true);
                    database.connection.commit();
                    System.out.println("Enabled: it can log in again with its current password and TOTP.");
                }
                default -> {
                    System.err.println("Unknown command " + command);
                    System.exit(2);
                }
            }
        }
    }

    private static void endAllSessions(OperatorDatabase database) throws IOException, SQLException {
        database.confirm("Type all to end every association's sessions: ", "all");
        try (PreparedStatement delete = database.connection.prepareStatement("DELETE FROM spring_session")) {
            int ended = delete.executeUpdate();
            database.connection.commit();
            System.out.println("Sessions ended: " + ended + ".");
        }
    }

    private static void setEnabled(OperatorDatabase database, long id, boolean enabled) throws SQLException {
        try (PreparedStatement update = database.connection.prepareStatement(
                "UPDATE association SET enabled = ?, updated_at = now() WHERE id = ?")) {
            update.setBoolean(1, enabled);
            update.setLong(2, id);
            update.executeUpdate();
        }
    }
}
