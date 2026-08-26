package com.example.opencourt.sportscenters.courts.model;

public record Photo(
    Long id,
    String name
) {
    public Photo(Long id, String name) {
        this.id = id;
        checkValidName(name);
        this.name = name;
    }

    private void checkValidName(String checkName) {
        if (checkName == null) {
            throw new IllegalArgumentException("Name must not be null");
        }
        if (checkName.isBlank()) {
            throw new IllegalArgumentException("Name must not be blank");
        }
    }
}
