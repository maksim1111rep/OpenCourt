package com.example.opencourt.sportscenters.courts.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record Court(
        UUID id,

        String name,

        CourtType type,
        CourtConfiguration configuration,
        CourtMaterial material,

        Boolean lighting,
        Integer height,
        CourtMarking marking,
        List<Photo> photos
) {
    public Court(UUID id, String name, CourtType type, CourtConfiguration configuration, CourtMaterial material,
                 Boolean lighting, Integer height, CourtMarking marking, List<Photo> photos) {
        this.id = id;
        checkValidName(name);
        this.name = name;
        this.type = type;
        this.configuration = configuration;
        this.material = material;
        this.lighting = lighting;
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
    }
}
