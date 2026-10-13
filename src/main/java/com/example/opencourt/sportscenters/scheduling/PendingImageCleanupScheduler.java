package com.example.opencourt.sportscenters.scheduling;

import com.example.opencourt.sportscenters.service.PendingImageCleanupService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PendingImageCleanupScheduler {

    private final PendingImageCleanupService pendingImageCleanupService;

    public PendingImageCleanupScheduler(PendingImageCleanupService pendingImageCleanupService) {
        this.pendingImageCleanupService = pendingImageCleanupService;
    }

    @Scheduled(initialDelayString = "${app.images.pending-upload-cleanup.initial-delay}",
            fixedDelayString = "${app.images.pending-upload-cleanup.fixed-delay}")
    public void run() {
        pendingImageCleanupService.cleanup();
    }
}
