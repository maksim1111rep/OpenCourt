package com.example.opencourt.user.model;

import java.util.HashSet;
import java.util.Set;

public record AppUser(Long id, String username, Set<UserRole> role) {
    private static final int MIN_USERNAME_LENGTH = 5;
    private static final int MAX_USERNAME_LENGTH = 32;

    public AppUser {
        checkValidUsername(username);
        role = new HashSet<>(role);
    }

    private void checkValidUsername(String checkUsername) {
        if (checkUsername == null) {
            throw new IllegalArgumentException("Username must not be null");
        }
        if (checkUsername.length() < MIN_USERNAME_LENGTH || checkUsername.length() > MAX_USERNAME_LENGTH) {
            throw new IllegalArgumentException("Username must be between 5 and 32 characters long");
        }
        if (!checkUsername.matches("[\\x21-\\x7E]+")) {
            throw new IllegalArgumentException("Username must contain only printable ASCII characters without spaces");
        }
    }

    public Set<UserRole> role() {
        return Set.copyOf(role);
    }
}
