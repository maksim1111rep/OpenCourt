package com.example.opencourt.sportscenters.controller.request;

import jakarta.validation.constraints.NotNull;

public record AssignSportsCenterAdminRequest(
        @NotNull(message = "User ID must not be null")
        Long userId
) {
}
