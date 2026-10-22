package com.example.opencourt.sportscenters.service.exception;

public class SportsCenterVersionRequiredException extends RuntimeException {

    public SportsCenterVersionRequiredException() {
        super("Sports center version is required");
    }
}
