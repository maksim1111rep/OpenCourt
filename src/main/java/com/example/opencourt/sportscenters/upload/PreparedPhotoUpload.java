package com.example.opencourt.sportscenters.upload;

import java.util.UUID;

public record PreparedPhotoUpload(
        UUID tempId,
        String name,
        String mimeType,
        Long sizeBytes,
        byte[] file
) {}
