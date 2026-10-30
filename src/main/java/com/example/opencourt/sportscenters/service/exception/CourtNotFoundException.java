package com.example.opencourt.sportscenters.service.exception;

import java.util.UUID;

public class CourtNotFoundException extends RuntimeException {

    public CourtNotFoundException(UUID id) {
        super("Could not find court with id: " + id);
    }
}
