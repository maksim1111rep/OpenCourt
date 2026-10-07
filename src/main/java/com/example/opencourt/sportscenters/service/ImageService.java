package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.upload.PhotoUpload;
import com.example.opencourt.sportscenters.validation.ImageValidator;
import com.example.opencourt.storage.StorageService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
public class ImageService {
    private final StorageService storageService;
    private final ImageValidator imageValidator;

    public ImageService(StorageService storageService, ImageValidator imageValidator) {
        this.storageService = storageService;
        this.imageValidator = imageValidator;
    }

    public void upload(PhotoUpload photoUpload) {
        byte[] file = photoUpload.file();
        String realMimeType = imageValidator.validate(file);
        if (!realMimeType.equals(photoUpload.mimeType())) {
            throw new IllegalArgumentException("Stated file type not equals to real file type");
        }
        storageService.upload(file, photoUpload.name(), photoUpload.mimeType());
    }

    public void delete(String imageKey) {
        if (imageKey == null) {
            throw new IllegalArgumentException("Image object key must not be null");
        }
        storageService.delete(imageKey);
    }

    public Optional<Instant> getLastModificationTime(String imageKey) {
        if (imageKey == null) {
            throw new IllegalArgumentException("Image object key must not be null");
        }
        return storageService.getLastModificationTime(imageKey);
    }
}
