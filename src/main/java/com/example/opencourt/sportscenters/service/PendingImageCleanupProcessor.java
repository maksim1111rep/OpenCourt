package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class PendingImageCleanupProcessor {

    private final Duration pendingUploadMaxAge;
    private static final Logger logger = LoggerFactory.getLogger(PendingImageCleanupProcessor.class);

    private final ImageService imageService;
    private final PhotoRepository photoRepository;
    private final PendingImageUploadRepository pendingImageUploadRepository;

    public PendingImageCleanupProcessor(ImageService imageService, PhotoRepository photoRepository,
                                        PendingImageUploadRepository pendingImageUploadRepository,
                                        @Value("${app.images.pending-upload-max-age}") Duration pendingUploadMaxAge) {
        this.imageService = imageService;
        this.photoRepository = photoRepository;
        this.pendingImageUploadRepository = pendingImageUploadRepository;
        this.pendingUploadMaxAge = pendingUploadMaxAge;
    }

    public void process(PendingImageUploadEntity uploadEntity) {
        String imageKey = uploadEntity.getLoadingImageKey();
        Optional<Instant> optionalImageLastModified = imageService.getLastModificationTime(imageKey);
        Optional<PhotoEntity> optionalPhoto = photoRepository.findByName(imageKey);
        if (optionalPhoto.isPresent()) {
            if (optionalImageLastModified.isPresent()) {
                deletePendingImageUploadRecord(uploadEntity);
            } else {
                logger.error("Image consistency violation: photo record exists, " +
                                "but the image is missing from storage. photoId={}, imageKey={}, pendingUploadId={}",
                        optionalPhoto.get().getId(), imageKey, uploadEntity.getId());
            }
        } else {
            if (optionalImageLastModified.isPresent()) {
                Instant imageLastModified = optionalImageLastModified.get();
                if (imageLastModified.isBefore(Instant.now().minus(pendingUploadMaxAge))) {
                    try {
                        imageService.delete(imageKey);
                        deletePendingImageUploadRecord(uploadEntity);
                    } catch (Exception e) {
                        logger.warn("Image deletion exception. imageKey={}, pendingUploadId={}",
                                imageKey, uploadEntity.getId(), e);
                    }
                }
            } else {
                Instant pendingUploadCreatedAt = uploadEntity.getCreatedAt();
                if (pendingUploadCreatedAt != null &&
                        pendingUploadCreatedAt.isBefore(Instant.now().minus(pendingUploadMaxAge))) {
                    deletePendingImageUploadRecord(uploadEntity);
                }
            }
        }
    }

    private void deletePendingImageUploadRecord(PendingImageUploadEntity pendingImageUploadEntity) {
        try {
            pendingImageUploadRepository.delete(pendingImageUploadEntity);
        } catch (Exception e) {
            logger.warn("Could not delete pending image key {}", pendingImageUploadEntity.getLoadingImageKey(), e);
        }
    }
}
