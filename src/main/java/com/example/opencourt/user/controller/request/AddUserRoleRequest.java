package com.example.opencourt.user.controller.request;

import com.example.opencourt.user.model.UserRole;
import jakarta.validation.constraints.NotNull;

public record AddUserRoleRequest(
        @NotNull(message = "Role must not be null")
        UserRole role
) {
}
