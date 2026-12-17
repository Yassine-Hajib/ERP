package model;

import java.util.Objects;

/** Session identity only: never contains a password or its hash. */
public record User(long id, String username, Role role) {
    public User {
        if (id <= 0) throw new IllegalArgumentException("Invalid user id");
        Objects.requireNonNull(username);
        Objects.requireNonNull(role);
    }
}
