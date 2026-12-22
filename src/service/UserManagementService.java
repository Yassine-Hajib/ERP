package service;

import dao.UserDao;
import dao.UserManagementDao;
import model.*;
import security.*;
import java.sql.*;
import java.util.*;

public final class UserManagementService {
    private final UserDao tx = new UserDao();
    private final UserManagementDao dao = new UserManagementDao();

    private UserSummary current(Connection c, boolean admin) throws SQLException {
        User session = SessionManager.requireAuthenticated();
        UserSummary actor = dao.find(c,session.id()).orElseThrow(()->new SecurityException("Session invalide."));
        if (!actor.active() || actor.locked() || actor.role()!=session.role() || !actor.username().equals(session.username()))
            throw new SecurityException("Session modifiée ou compte bloqué. Reconnectez-vous.");
        if (admin && actor.role()!=Role.ADMIN) throw new SecurityException("Accès administrateur requis.");
        return actor;
    }

    private UserSummary target(Connection c,long id) throws SQLException {
        var actor = current(c,true);
        if (actor.id()==id) throw new IllegalArgumentException("Utilisez Mon profil pour votre propre compte.");
        return dao.find(c,id).orElseThrow(()->new IllegalArgumentException("Compte introuvable."));
    }

    public void validateSession() throws SQLException {
        tx.transaction(c->{current(c,false);return null;});
    }

    public List<UserSummary> list() throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        return tx.transaction(c->{ current(c,true); return dao.list(c); });
    }

    public void create(String username,char[] password,Role role) throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        String name=username==null?"":username.trim().toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9._-]{3,60}")) throw new IllegalArgumentException("Identifiant : 3 à 60 caractères (a-z, chiffres, . _ -).");
        Objects.requireNonNull(role,"Choisissez un rôle.");
        String hash=PasswordHasher.hash(password);
        tx.transaction(c->{
            tx.lockUserTable(c);
            current(c,true);
            if (tx.exists(c,name)) throw new IllegalArgumentException("Cet identifiant existe déjà.");
            tx.insert(c,name,hash,role);
            return null;
        });
    }

    public void changeRole(long id,Role role) throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        Objects.requireNonNull(role);
        tx.transaction(c->{
            tx.lockUserTable(c);
            UserSummary user=target(c,id);
            if (user.active() && user.role()==Role.ADMIN && role!=Role.ADMIN && dao.activeAdmins(c)<=1)
                throw new IllegalArgumentException("Conservez au moins un administrateur actif.");
            dao.updateRole(c,id,role); return null;
        });
    }

    public void setActive(long id,boolean active) throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        tx.transaction(c->{
            tx.lockUserTable(c);
            UserSummary user=target(c,id);
            if (!active && user.active() && user.role()==Role.ADMIN && dao.activeAdmins(c)<=1)
                throw new IllegalArgumentException("Conservez au moins un administrateur actif.");
            dao.setActive(c,id,active); return null;
        });
    }

    public void unlock(long id) throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        tx.transaction(c->{tx.lockUserTable(c);target(c,id);dao.unlock(c,id);return null;});
    }

    public void resetPassword(long id,char[] password) throws SQLException {
        SessionManager.requirePermission(Permission.MANAGE_USERS);
        String hash=PasswordHasher.hash(password);
        tx.transaction(c->{tx.lockUserTable(c);target(c,id);dao.password(c,id,hash);return null;});
    }

    public void changeOwnPassword(char[] oldPassword,char[] newPassword) throws SQLException {
        User session=SessionManager.requireAuthenticated();
        String hash=PasswordHasher.hash(newPassword);
        boolean success=tx.transaction(c->{
            var a=tx.lockAccount(c,session.username()).orElseThrow(()->new SecurityException("Session invalide."));
            if (a.user().id()!=session.id() || a.user().role()!=session.role() || !a.active() || a.lockedNow())
                throw new SecurityException("Session modifiée ou compte bloqué. Reconnectez-vous.");
            if (!PasswordHasher.verify(oldPassword,a.passwordHash())) {
                int attempts=a.lockRecorded()?1:Math.min(5,a.failedAttempts()+1);
                tx.recordFailure(c,session.id(),attempts,attempts>=5); return false;
            }
            dao.password(c,session.id(),hash);return true;
        });
        if (!success) throw new SecurityException("Mot de passe actuel incorrect.");
    }
}
