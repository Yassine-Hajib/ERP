package model;
import java.time.LocalDateTime;

public record UserSummary(long id, String username, Role role, boolean active,
                          boolean locked, LocalDateTime lastLogin, LocalDateTime created) {
    public String status() { return !active ? "Inactif" : locked ? "Verrouillé" : "Actif"; }
}
