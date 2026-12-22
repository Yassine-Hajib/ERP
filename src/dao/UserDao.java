package dao;

import database.DbConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import model.Role;
import model.User;

/** SQL repository; service decides authentication policy and permissions. */
public final class UserDao {
    private static final Logger LOG = Logger.getLogger(UserDao.class.getName());

    public record Account(User user, String passwordHash, boolean active, int failedAttempts,
                          boolean lockRecorded, boolean lockedNow) {
        @Override public String toString() { return "Account[user=" + user + ", active=" + active + "]"; }
    }

    @FunctionalInterface
    public interface Work<T> { T run(Connection con) throws SQLException; }

    public <T> T transaction(Work<T> work) throws SQLException {
        DbConnection db = DbConnection.getDatabaseConnection();
        Connection con = db == null ? null : db.getConnection();
        if (con == null || con.isClosed()) throw new SQLException("Oracle indisponible.");
        // The legacy app shares a connection. Never commit someone else's transaction.
        if (!con.getAutoCommit()) throw new SQLException("Connexion déjà en transaction.");
        con.setAutoCommit(false);
        boolean safeToRestore = false;
        try {
            T result = work.run(con);
            con.commit();
            safeToRestore = true;
            return result;
        } catch (SQLException | RuntimeException ex) {
            try {
                con.rollback();
                safeToRestore = true;
            } catch (SQLException rollback) {
                ex.addSuppressed(rollback);
                LOG.log(Level.SEVERE, "Rollback authentication impossible; reconnecter Oracle.", rollback);
            }
            throw ex;
        } finally {
            if (safeToRestore) {
                try { con.setAutoCommit(true); }
                catch (SQLException ex) { LOG.log(Level.SEVERE, "Connexion à rétablir après transaction.", ex); }
            }
        }
    }

    public Optional<Account> lockAccount(Connection con, String username) throws SQLException {
        String sql = """
                SELECT user_id, username, password_hash, role, active, failed_attempts, locked_until,
                       CASE WHEN locked_until > CAST(SYSTIMESTAMP AS TIMESTAMP)
                            THEN 1 ELSE 0 END AS locked_now
                FROM app_users WHERE username = ? FOR UPDATE
                """;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                Role role;
                try { role = Role.valueOf(rs.getString("role")); }
                catch (IllegalArgumentException | NullPointerException ex) {
                    throw new SQLException("Rôle utilisateur invalide.", ex);
                }
                User user = new User(rs.getLong("user_id"), rs.getString("username"), role);
                Account account = new Account(user, rs.getString("password_hash"),
                        rs.getInt("active") == 1, rs.getInt("failed_attempts"),
                        rs.getTimestamp("locked_until") != null, rs.getInt("locked_now") == 1);
                return Optional.of(account);
            }
        }
    }

    public void recordSuccess(Connection con, long id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("""
                UPDATE app_users SET failed_attempts=0, locked_until=NULL,
                     last_login=CAST(SYSTIMESTAMP AS TIMESTAMP)
                WHERE user_id=?
                """)) {
            ps.setLong(1, id);
            requireOne(ps.executeUpdate());
        }
    }

    public void recordFailure(Connection con, long id, int count, boolean lock) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("""
                UPDATE app_users SET failed_attempts=?,
                     locked_until=CASE WHEN ?=1 THEN CAST(SYSTIMESTAMP AS TIMESTAMP)
                                                  + INTERVAL '5' MINUTE ELSE NULL END
                WHERE user_id=?
                """)) {
            ps.setInt(1, count);
            ps.setInt(2, lock ? 1 : 0);
            ps.setLong(3, id);
            requireOne(ps.executeUpdate());
        }
    }

    public boolean exists(Connection con, String username) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM app_users WHERE username=?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1) > 0;
            }
        }
    }

    public long countUsers(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM app_users");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    public void lockUserTable(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("LOCK TABLE app_users IN EXCLUSIVE MODE")) {
            ps.execute();
        }
    }

    public void insert(Connection con, String username, String passwordHash, Role role) throws SQLException {
        String sql = """
                INSERT INTO app_users (user_id, username, password_hash, role, active, failed_attempts, created)
                VALUES (app_users_seq.NEXTVAL, ?, ?, ?, 1, 0, SYSTIMESTAMP)
                """;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, role.name());
            requireOne(ps.executeUpdate());
        }
    }

    private static void requireOne(int count) throws SQLException {
        if (count != 1) throw new SQLException("Opération utilisateur incomplète.");
    }
}
