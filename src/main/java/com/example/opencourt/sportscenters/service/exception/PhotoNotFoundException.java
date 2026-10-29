package com.example.opencourt.sportscenters.service.exception;

import java.util.UUID;

public class PhotoNotFoundException extends RuntimeException {

    public PhotoNotFoundException(UUID id) {
        super("Could not find photo with id: " + id);
    }
}
