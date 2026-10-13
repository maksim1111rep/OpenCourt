package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PendingImageCleanupService {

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
            pendingImageCleanupProcessor.process(uploadEntity);
        }
    }
}
