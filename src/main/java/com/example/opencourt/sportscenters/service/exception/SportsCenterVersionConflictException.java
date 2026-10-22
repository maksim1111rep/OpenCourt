package com.example.opencourt.sportscenters.service.exception;

public class SportsCenterVersionConflictException extends RuntimeException {

    public SportsCenterVersionConflictException() {
        super("Sports center was changed while you were editing it");
    }
}
