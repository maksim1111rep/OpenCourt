package com.example.opencourt.user.service.exception;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(Long userId) {
        super("Could not find user with id: " + userId);
    }
}
