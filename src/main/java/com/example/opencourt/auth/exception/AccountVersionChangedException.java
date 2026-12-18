package com.example.opencourt.auth.exception;

import org.springframework.security.core.AuthenticationException;

public class AccountVersionChangedException extends AuthenticationException {

    public AccountVersionChangedException() {
        super("Invalid username or password");
    }
}
