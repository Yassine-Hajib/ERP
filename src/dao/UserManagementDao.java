package dao;

import model.Role;
import model.UserSummary;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

public final class UserManagementDao {
    private static final String SELECT = """
        SELECT user_id,username,role,active,last_login,created,
          CASE WHEN locked_until > CAST(SYSTIMESTAMP AS TIMESTAMP) THEN 1 ELSE 0 END AS locked_now
        FROM app_users
        """;
    public List<UserSummary> list(Connection c) throws SQLException {
        List<UserSummary> users = new ArrayList<>();
        try (var ps = c.prepareStatement(SELECT+" ORDER BY username"); var rs = ps.executeQuery()) {
            while (rs.next()) users.add(row(rs));
        }
        return List.copyOf(users);
    }

    public Optional<UserSummary> find(Connection c,long id) throws SQLException {
        try (var ps = c.prepareStatement(SELECT+" WHERE user_id=?")) {
            ps.setLong(1,id);
            try (var rs=ps.executeQuery()) { return rs.next() ? Optional.of(row(rs)) : Optional.empty(); }
        }
    }

    public long activeAdmins(Connection c) throws SQLException {
        try (var ps=c.prepareStatement("SELECT COUNT(*) FROM app_users WHERE role='ADMIN' AND active=1");
             var rs=ps.executeQuery()) { rs.next(); return rs.getLong(1); }
    }

    public void updateRole(Connection c,long id,Role role) throws SQLException {
        try (var ps=c.prepareStatement("UPDATE app_users SET role=? WHERE user_id=?")) {
            ps.setString(1,role.name()); ps.setLong(2,id); check(ps.executeUpdate());
        }
    }

    public void setActive(Connection c,long id,boolean active) throws SQLException {
        try (var ps=c.prepareStatement("UPDATE app_users SET active=? WHERE user_id=?")) {
            ps.setInt(1,active?1:0); ps.setLong(2,id); check(ps.executeUpdate());
        }
    }

    public void unlock(Connection c,long id) throws SQLException {
        try (var ps=c.prepareStatement("UPDATE app_users SET failed_attempts=0, locked_until=NULL WHERE user_id=?")) {
            ps.setLong(1,id); check(ps.executeUpdate());
        }
    }

    public void password(Connection c,long id,String hash) throws SQLException {
        try (var ps=c.prepareStatement("UPDATE app_users SET password_hash=?, failed_attempts=0, locked_until=NULL WHERE user_id=?")) {
            ps.setString(1,hash); ps.setLong(2,id); check(ps.executeUpdate());
        }
    }

    private static void check(int rows) throws SQLException {
        if (rows!=1) throw new SQLException("Compte introuvable.");
    }
    private static UserSummary row(ResultSet r) throws SQLException {
        return new UserSummary(r.getLong("user_id"),r.getString("username"),Role.valueOf(r.getString("role")),
                r.getInt("active")==1,r.getInt("locked_now")==1, time(r,"last_login"),time(r,"created"));
    }
    private static LocalDateTime time(ResultSet r,String col) throws SQLException {
        var t=r.getTimestamp(col); return t==null?null:t.toLocalDateTime();
    }
}
