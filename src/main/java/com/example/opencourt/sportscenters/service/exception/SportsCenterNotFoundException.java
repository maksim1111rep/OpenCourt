package com.example.opencourt.sportscenters.service.exception;

import java.util.UUID;

public class SportsCenterNotFoundException extends RuntimeException {
    public SportsCenterNotFoundException(UUID id) {
        super("Could not find SportsCenter with id: " + id);
    }
}
