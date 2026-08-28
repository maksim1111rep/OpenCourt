package com.example.opencourt.sportscenters.courts.model;

import java.util.UUID;

public record Photo(
        UUID id,
        String name,
        String mimeType,
        Long sizeBytes,
        Integer position
) {
    private static final int MAX_NAME_LENGTH = 256;
    private static final int MAX_MIME_TYPE_LENGTH = 32;
    private static final int MIN_POSITION = 1;
    private static final int MAX_POSITION = 9;

    public Photo(UUID id, String name, String mimeType, Long sizeBytes, Integer position) {
        this.id = id;
        checkValidName(name);
        this.name = name;
        checkValidMimeType(mimeType);
        this.mimeType = mimeType;
        checkValidSizeBytes(sizeBytes);
        this.sizeBytes = sizeBytes;
        checkValidPosition(position);
        this.position = position;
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

    private void checkValidMimeType(String checkMimeType) {
        if (checkMimeType == null) {
            throw new IllegalArgumentException("MIME type must not be null");
        }
        if (checkMimeType.isBlank()) {
            throw new IllegalArgumentException("MIME type must not be blank");
        }
        if (checkMimeType.length() > MAX_MIME_TYPE_LENGTH) {
            throw new IllegalArgumentException("MIME type must not be longer than 32 characters");
        }
    }

    private void checkValidSizeBytes(Long checkSizeBytes) {
        if (checkSizeBytes == null) {
            throw new IllegalArgumentException("File size must not be null");
        }
        if (checkSizeBytes <= 0) {
            throw new IllegalArgumentException("File size must be greater than 0 bytes");
        }
    }

    private void checkValidPosition(Integer checkPosition) {
        if (checkPosition == null) {
            throw new IllegalArgumentException("Position must not be null");
        }
        if (checkPosition < MIN_POSITION || checkPosition > MAX_POSITION) {
            throw new IllegalArgumentException("Position must be between 1 and 9");
        }
    }
}
