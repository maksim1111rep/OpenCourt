package com.example.opencourt.sportscenters.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public record Court(
        UUID id,

        String name,
        Short position,

        CourtType type,
        CourtConfiguration configuration,
        CourtMaterial material,

        Boolean lighting,
        Short height,
        CourtMarking marking,
        List<Photo> photos
) {
    private static final int MAX_NAME_LENGTH = 256;
    private static final int MIN_POSITION = 1;
    private static final int MAX_POSITION = 20;
    private static final int MIN_HOOP_HEIGHT_CM = 100;
    private static final int MAX_HOOP_HEIGHT_CM = 500;

    public Court(UUID id, String name, Short position, CourtType type, CourtConfiguration configuration,
                 CourtMaterial material, Boolean lighting, Short height, CourtMarking marking, List<Photo> photos) {
        this.id = id;
        checkValidName(name);
        this.name = name;
        checkValidPosition(position);
        this.position = position;
        this.type = type;
        this.configuration = configuration;
        this.material = material;
        this.lighting = lighting;
        checkValidHeight(height);
        this.height = height;
        this.marking = marking;
        checkValidListPhotos(photos);
        this.photos = new ArrayList<>(photos);
    }

    public List<Photo> photos() {
        return List.copyOf(photos);
    }

    private void checkValidName(String checkName) {
        if (checkName == null) {
            throw new IllegalArgumentException("Name must not be null");
        }
        if (checkName.isBlank()) {
            throw new IllegalArgumentException("Name must not be blank");
        }
        if (checkName.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Name must not be longer than 256 characters");
        }
    }

    private void checkValidHeight(Short checkHeight) {
        if (checkHeight != null && (checkHeight < MIN_HOOP_HEIGHT_CM || checkHeight > MAX_HOOP_HEIGHT_CM)) {
            throw new IllegalArgumentException("Hoop height must be between 100 and 500 cm");
        }
    }

    private void checkValidPosition(Short checkPosition) {
        if (checkPosition == null) {
            throw new IllegalArgumentException("Position must not be null");
        }
        if (checkPosition < MIN_POSITION || checkPosition > MAX_POSITION) {
            throw new IllegalArgumentException("Position must be between 1 and 20");
        }
    }

    private void checkValidListPhotos(List<Photo> checkPhotos) {
        if (checkPhotos == null) {
            throw new IllegalArgumentException("List of photos must not be null");
        }
        for (Photo photo : checkPhotos) {
            if (photo == null) {
                throw new IllegalArgumentException("Photo in the list must not be null");
            }
        }
        if (checkPhotos.size() > 9) {
            throw new IllegalArgumentException("The number of photos should not exceed 9");
        }
        HashSet<Short> positions = new HashSet<>();
        for (Photo photo : checkPhotos) {
            if (!positions.add(photo.position())) {
                throw new IllegalArgumentException("Photo positions must be unique for court");
            }
        }
        for (short position = 1; position <= checkPhotos.size(); position++) {
            if (!positions.contains(position)) {
                throw new IllegalArgumentException("Photo positions must be continuous starting from 1");
            }
        }
    }
}
