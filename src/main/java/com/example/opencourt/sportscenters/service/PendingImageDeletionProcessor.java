package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class PendingImageDeletionProcessor {

    private static final Logger logger = LoggerFactory.getLogger(PendingImageDeletionProcessor.class);

    private final ImageService imageService;
    private final PhotoRepository photoRepository;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;
    private final Duration pendingDeletionMaxAge;

    public PendingImageDeletionProcessor(ImageService imageService, PhotoRepository photoRepository,
                                         PendingImageDeletionRepository pendingImageDeletionRepository,
                                         @Value("${app.images.pending-deletion-max-age}")
                                         Duration pendingDeletionMaxAge) {
        this.imageService = imageService;
        this.photoRepository = photoRepository;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
        this.pendingDeletionMaxAge = pendingDeletionMaxAge;
    }

    public void process(PendingImageDeletionEntity deletionEntity) {
        String imageKey = deletionEntity.getImageKey();
        Optional<PhotoEntity> optionalPhoto = photoRepository.findByName(imageKey);
        if (optionalPhoto.isPresent()) {
            logger.error("Image consistency violation: deletion task exists, but the photo record is still present. " +
                            "photoId={}, imageKey={}, pendingDeletionId={}",
                    optionalPhoto.get().getId(), imageKey, deletionEntity.getId());
            return;
        }

        Optional<Instant> optionalImageLastModified = imageService.getLastModificationTime(imageKey);
        if (optionalImageLastModified.isEmpty()) {
            deletePendingImageDeletionRecord(deletionEntity);
            return;
        }

        Instant pendingDeletionCreatedAt = deletionEntity.getCreatedAt();
        if (!pendingDeletionCreatedAt.isBefore(Instant.now().minus(pendingDeletionMaxAge))) {
            return;
        }

        try {
            imageService.delete(imageKey);
        } catch (Exception e) {
            logger.warn("Image deletion exception. imageKey={}, pendingDeletionId={}",
                    imageKey, deletionEntity.getId(), e);
            return;
        }

        deletePendingImageDeletionRecord(deletionEntity);
    }

    private void deletePendingImageDeletionRecord(PendingImageDeletionEntity deletionEntity) {
        try {
            pendingImageDeletionRepository.delete(deletionEntity);
        } catch (Exception e) {
            logger.warn("Could not delete pending image deletion task. imageKey={}, pendingDeletionId={}",
                    deletionEntity.getImageKey(), deletionEntity.getId(), e);
        }
    }
}
