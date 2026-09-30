package com.example.opencourt.storage;

public interface StorageService {
    void upload(byte[] file, String objectKey, String contentType);

    void delete(String objectKey);
}
