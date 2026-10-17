package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PendingImageDeletionService {

    private static final Logger logger = LoggerFactory.getLogger(PendingImageDeletionService.class);

    private final PendingImageDeletionProcessor pendingImageDeletionProcessor;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;

    public PendingImageDeletionService(PendingImageDeletionRepository pendingImageDeletionRepository,
                                       PendingImageDeletionProcessor pendingImageDeletionProcessor) {
        this.pendingImageDeletionProcessor = pendingImageDeletionProcessor;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
    }

    public void cleanup() {
        List<PendingImageDeletionEntity> pendingImageDeletions =
                pendingImageDeletionRepository.findFirst50ByOrderByCreatedAtDesc();
        for (PendingImageDeletionEntity deletionEntity : pendingImageDeletions) {
            try {
                pendingImageDeletionProcessor.process(deletionEntity);
            } catch (Exception e) {
                logger.warn("Could not process pending image deletion. imageKey={}, pendingDeletionId={}",
                        deletionEntity.getImageKey(), deletionEntity.getId(), e);
            }
        }
    }
}
