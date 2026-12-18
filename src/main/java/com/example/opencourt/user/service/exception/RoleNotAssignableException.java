package com.example.opencourt.user.service.exception;

import com.example.opencourt.user.model.UserRole;

public class RoleNotAssignableException extends RuntimeException {

    public RoleNotAssignableException(UserRole role) {
        super("Role cannot be assigned through this operation: " + role);
    }
}
