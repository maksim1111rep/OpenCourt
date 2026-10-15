package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PendingImageCleanupService {

    private static final Logger logger = LoggerFactory.getLogger(PendingImageCleanupService.class);

    private final PendingImageCleanupProcessor pendingImageCleanupProcessor;
    private final PendingImageUploadRepository pendingImageUploadRepository;

    public PendingImageCleanupService(PendingImageUploadRepository pendingImageUploadRepository,
                                      PendingImageCleanupProcessor pendingImageCleanupProcessor) {
        this.pendingImageCleanupProcessor = pendingImageCleanupProcessor;
        this.pendingImageUploadRepository = pendingImageUploadRepository;
    }

    public void cleanup() {
        List<PendingImageUploadEntity> pendingImageUploads =
                pendingImageUploadRepository.findFirst50ByOrderByCreatedAtDesc();
        for (PendingImageUploadEntity uploadEntity : pendingImageUploads) {
            try {
                pendingImageCleanupProcessor.process(uploadEntity);
            } catch (Exception e) {
                logger.warn("Could not process pending image upload. imageKey={}, pendingUploadId={}",
                        uploadEntity.getLoadingImageKey(), uploadEntity.getId(), e);
            }
        }
    }
}
