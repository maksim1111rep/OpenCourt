package com.example.opencourt.user.service.exception;

import com.example.opencourt.user.model.UserRole;

public class RoleNotRevocableException extends RuntimeException {

    public RoleNotRevocableException(UserRole role) {
        super("Role cannot be revoked through this operation: " + role);
    }
}
