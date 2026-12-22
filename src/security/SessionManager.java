package security;

import java.util.Objects;
import java.util.Optional;
import model.User;

/** One memory-only session for the desktop process. */
public final class SessionManager {
    private static volatile User currentUser;
    private SessionManager() {}

    public static void open(User user) {
        currentUser = Objects.requireNonNull(user);
    }

    public static Optional<User> current() {
        return Optional.ofNullable(currentUser);
    }

    public static boolean isAuthenticated() {
        return currentUser != null;
    }

    public static boolean hasPermission(Permission permission) {
        User user = currentUser;
        return user != null && user.role().allows(permission);
    }

    public static User requireAuthenticated() {
        User user = currentUser;
        if (user == null) throw new SecurityException("Authentication required");
        return user;
    }

    public static void requirePermission(Permission permission) {
        if (!hasPermission(permission)) throw new SecurityException("Access denied");
    }

    public static void clear() {
        currentUser = null;
    }
}
