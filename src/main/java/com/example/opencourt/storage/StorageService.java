package com.example.opencourt.storage;

import java.time.Instant;
import java.util.Optional;

public interface StorageService {
    void upload(byte[] file, String objectKey, String contentType);

    void delete(String objectKey);

    Optional<Instant> getLastModificationTime(String objectKey);
}
