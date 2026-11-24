package com.example.opencourt.user.model;

import java.util.HashSet;
import java.util.Set;

public record AppUser(Long id, String username, Set<UserRole> role) {
    public AppUser {
        role = new HashSet<>(role);
    }

    public Set<UserRole> role() {
        return Set.copyOf(role);
    }
}
