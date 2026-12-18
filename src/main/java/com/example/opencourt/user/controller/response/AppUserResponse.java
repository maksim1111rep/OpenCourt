package com.example.opencourt.user.controller.response;

import com.example.opencourt.user.model.UserRole;

import java.util.HashSet;
import java.util.Set;

public record AppUserResponse(
        Long id,
        String username,
        Set<UserRole> roles
) {
    public AppUserResponse {
        roles = new HashSet<>(roles);
    }

    @Override
    public Set<UserRole> roles() {
        return Set.copyOf(roles);
    }
}
