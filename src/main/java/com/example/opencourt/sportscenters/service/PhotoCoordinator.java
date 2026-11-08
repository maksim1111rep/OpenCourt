package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.sportscenters.upload.PhotoUpload;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PhotoCoordinator {

    private static final Logger logger = LoggerFactory.getLogger(PhotoCoordinator.class);

    private final ImageService imageService;
    private final PendingImageUploadRepository pendingImageUploadRepository;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;

    public PhotoCoordinator(ImageService imageService, PendingImageUploadRepository pendingImageUploadRepository,
                            PendingImageDeletionRepository pendingImageDeletionRepository) {
        this.imageService = imageService;
        this.pendingImageUploadRepository = pendingImageUploadRepository;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
    }

    public List<String> upload(Map<UUID, MultipartFile> files,
                               Map<UUID, PreparedPhotoMetadata> metadataByTempId) throws IOException {
        List<String> attemptedImageKeys = new ArrayList<>();
        try {
            for (Map.Entry<UUID, PreparedPhotoMetadata> entry : metadataByTempId.entrySet()) {
                MultipartFile file = files.get(entry.getKey());
                PreparedPhotoMetadata metadata = entry.getValue();
                PhotoUpload photoUpload = new PhotoUpload(metadata.name(), metadata.mimeType(), file.getBytes());
                attemptedImageKeys.add(photoUpload.name());
                pendingImageUploadRepository.save(new PendingImageUploadEntity(photoUpload.name()));
                imageService.upload(photoUpload);
            }
            return attemptedImageKeys;
        } catch (Exception originalException) {
            compensate(attemptedImageKeys, originalException);
            throw originalException;
        }
    }

    public void compensate(List<String> imageKeys, Exception originalException) {
        for (String imageKey : imageKeys) {
            try {
                imageService.delete(imageKey);
                pendingImageUploadRepository.deleteByLoadingImageKey(imageKey);
            } catch (RuntimeException compensationException) {
                originalException.addSuppressed(compensationException);
            }
        }
    }

    public void complete(List<String> imageKeys) {
        for (String imageKey : imageKeys) {
            try {
                pendingImageUploadRepository.deleteByLoadingImageKey(imageKey);
            } catch (RuntimeException exception) {
                logger.warn("Could not delete pending image key {}", imageKey, exception);
            }
        }
    }

    public void delete(List<String> imageKeys) {
        for (String imageKey : imageKeys) {
            try {
                imageService.delete(imageKey);
                pendingImageDeletionRepository.deleteByImageKey(imageKey);
            } catch (RuntimeException exception) {
                logger.warn("Could not complete image deletion for key {}", imageKey, exception);
            }
        }
    }
}
