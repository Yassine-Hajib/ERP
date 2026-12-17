package main;

import java.io.Console;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import model.Role;
import model.User;
import security.SessionManager;
import service.AuthService;

/**
 * Local maintenance tool. Run from a real terminal, never pass a password as an argument.
 * Modes: bootstrap (first ADMIN), create-user (requires ADMIN credentials).
 */
public final class UserAdminTool {
    private UserAdminTool() {}

    public static void main(String[] args) {
        if (args.length != 1 || !("bootstrap".equals(args[0]) || "create-user".equals(args[0]))) {
            System.err.println("Usage: main.UserAdminTool bootstrap | create-user");
            System.exit(2);
        }
        Console console = System.console();
        if (console == null) {
            System.err.println("Utilisez Windows Terminal / PowerShell avec une console interactive.");
            System.exit(2);
        }
        try {
            AuthService service = new AuthService();
            if ("bootstrap".equals(args[0])) {
                String username = requiredLine(console, "Identifiant du premier administrateur : ");
                char[] password = newPassword(console);
                try {
                    service.bootstrapAdministrator(username, password);
                    console.printf("Premier compte ADMIN créé.%n");
                } finally {
                    Arrays.fill(password, '\0');
                }
            } else {
                String admin = requiredLine(console, "Identifiant administrateur : ");
                char[] adminPassword = requiredPassword(console, "Mot de passe administrateur : ");
                User actor;
                try {
                    actor = service.authenticate(admin, adminPassword).filter(u -> u.role() == Role.ADMIN)
                            .orElseThrow(() -> new SecurityException("Authentification administrateur refusée."));
                } finally {
                    Arrays.fill(adminPassword, '\0');
                }
                SessionManager.open(actor);
                String name = requiredLine(console, "Nouvel identifiant : ");
                Role role = Role.valueOf(requiredLine(console, "Rôle (ADMIN / CASHIER / STOCK) : ").trim()
                        .toUpperCase(Locale.ROOT));
                char[] password = newPassword(console);
                try {
                    service.createUser(name, password, role);
                    console.printf("Compte créé avec rôle %s.%n", role);
                } finally {
                    Arrays.fill(password, '\0');
                }
            }
        } catch (SQLException ex) {
            System.err.println("Opération Oracle impossible (code " + ex.getErrorCode() + "). Vérifiez la migration et la connexion.");
            System.exit(1);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            System.err.println("Opération refusée : " + ex.getMessage());
            System.exit(1);
        } finally {
            SessionManager.clear();
        }
        // The CLI runs in its own process; the legacy DB singleton is not reused afterwards.
        System.exit(0);
    }

    private static String requiredLine(Console console, String prompt) {
        String value = console.readLine("%s", prompt);
        if (value == null) throw new IllegalArgumentException("Saisie annulée.");
        return value;
    }

    private static char[] requiredPassword(Console console, String prompt) {
        char[] value = console.readPassword("%s", prompt);
        if (value == null) throw new IllegalArgumentException("Saisie annulée.");
        return value;
    }

    private static char[] newPassword(Console console) {
        char[] first = requiredPassword(console, "Nouveau mot de passe (15 caractères minimum) : ");
        try {
            char[] second = requiredPassword(console, "Confirmer le mot de passe : ");
            try {
                if (!Arrays.equals(first, second)) throw new IllegalArgumentException("Les mots de passe diffèrent.");
                return first.clone();
            } finally {
                Arrays.fill(second, '\0');
            }
        } finally {
            Arrays.fill(first, '\0');
        }
    }
}
