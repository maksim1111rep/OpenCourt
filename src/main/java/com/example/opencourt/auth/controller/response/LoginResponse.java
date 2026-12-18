package com.example.opencourt.auth.controller.response;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType
) {
}
