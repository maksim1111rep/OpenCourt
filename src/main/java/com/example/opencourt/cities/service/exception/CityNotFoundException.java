package com.example.opencourt.cities.service.exception;

import java.util.UUID;

public class CityNotFoundException extends RuntimeException {
    public CityNotFoundException(UUID id) {
        super("Could not find City with id: " + id);
    }
}
