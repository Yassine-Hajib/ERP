package service;

import dao.UserDao;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import model.Role;
import model.User;
import security.PasswordHasher;
import security.Permission;
import security.SessionManager;

/** Authentication rules; no JavaFX or FXML dependencies. */
public final class AuthService {
    private static final int MAX_FAILURES = 5;
    private final UserDao dao;

    public AuthService() {
        this(new UserDao());
    }

    public AuthService(UserDao dao) {
        this.dao = Objects.requireNonNull(dao);
    }

    public Optional<User> authenticate(String input, char[] password) throws SQLException {
        String username = normalize(input);
        if (password == null || password.length < 1 || password.length > PasswordHasher.MAX_LENGTH) {
            return Optional.empty();
        }
        if (!validUsername(username)) {
            PasswordHasher.dummyWork(password);
            return Optional.empty();
        }
        return dao.transaction(con -> {
            Optional<UserDao.Account> found = dao.lockAccount(con, username);
            if (found.isEmpty()) {
                PasswordHasher.dummyWork(password);
                return Optional.empty();
            }
            UserDao.Account account = found.get();
            if (!account.active() || account.lockedNow()) {
                PasswordHasher.dummyWork(password);
                return Optional.empty();
            }
            if (!PasswordHasher.verify(password, account.passwordHash())) {
                int count = account.lockRecorded() ? 1
                        : Math.min(MAX_FAILURES, Math.max(0, account.failedAttempts()) + 1);
                dao.recordFailure(con, account.user().id(), count, count >= MAX_FAILURES);
                return Optional.empty();
            }
            dao.recordSuccess(con, account.user().id());
            return Optional.of(account.user());
        });
    }

    /** Offline bootstrap: only while the table has no users. */
    public void bootstrapAdministrator(String input, char[] password) throws SQLException {
        String username = checkedUsername(input);
        String hash = PasswordHasher.hash(password);
        dao.transaction(con -> {
            dao.lockUserTable(con);
            if (dao.countUsers(con) != 0) throw new IllegalStateException("Initialisation déjà effectuée.");
            dao.insert(con, username, hash, Role.ADMIN);
            return null;
        });
    }

    /** Used by an authenticated admin, including the local administration CLI. */
    public void createUser(String input, char[] password, Role role) throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        String username = checkedUsername(input);
        Objects.requireNonNull(role);
        String hash = PasswordHasher.hash(password);
        dao.transaction(con -> {
            if (dao.exists(con, username)) throw new IllegalArgumentException("Ce nom d'utilisateur existe déjà.");
            dao.insert(con, username, hash, role);
            return null;
        });
    }

    private static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean validUsername(String username) {
        return username.matches("[a-z0-9._-]{3,60}");
    }

    private static String checkedUsername(String input) {
        String username = normalize(input);
        if (!validUsername(username)) throw new IllegalArgumentException(
                "Identifiant : 3 à 60 caractères (lettres, chiffres, . _ -).");
        return username;
    }
}
