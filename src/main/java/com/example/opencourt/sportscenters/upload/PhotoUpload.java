package com.example.opencourt.sportscenters.upload;

public record PhotoUpload(
        String name,
        String mimeType,
        byte[] file
) {}
