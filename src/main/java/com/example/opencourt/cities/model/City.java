package com.example.opencourt.cities.model;

import java.util.UUID;

public record City(
        UUID id,
        String name,
        String region,
        Integer population
) {
    private static final int MAX_TEXT_LENGTH = 256;

    public City(UUID id, String name, String region, Integer population) {
        checkValidId(id);
        this.id = id;
        checkValidString(name, "Name of city");
        this.name = name;
        checkValidString(region, "Region of city");
        this.region = region;
        checkValidPopulation(population);
        this.population = population;
    }

    private void checkValidId(UUID checkId) {
        if (checkId == null) {
            throw new IllegalArgumentException("City ID must not be null");
        }
    }

    private void checkValidPopulation(Integer checkPopulation) {
        if (checkPopulation == null) {
            throw new IllegalArgumentException("Population must not be null");
        }
        if (checkPopulation <= 0) {
            throw new IllegalArgumentException("Population must be greater than 0");
        }
    }

    private void checkValidString(String value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException(fieldName + " must not be null");
        }
        if (value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        if (value.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException(fieldName + " must not be longer than 256 characters");
        }
    }
}
