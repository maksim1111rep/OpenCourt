package com.example.opencourt.auth.exception;

public class ReusedRefreshTokenException extends RuntimeException {
    public ReusedRefreshTokenException() {
        super("Refresh token has already been used");
    }
}
