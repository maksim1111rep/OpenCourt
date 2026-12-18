package com.example.opencourt.user.controller.response;

import com.example.opencourt.user.model.UserRole;

import java.util.Set;

public record AdminUserResponse(
        Long id,
        String username,
        Set<UserRole> roles,
        long version
) {
    public AdminUserResponse {
        roles = Set.copyOf(roles);
    }
}
