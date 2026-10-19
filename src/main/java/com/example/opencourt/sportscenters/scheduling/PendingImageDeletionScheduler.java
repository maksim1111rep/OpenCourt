package com.example.opencourt.sportscenters.scheduling;

import com.example.opencourt.sportscenters.service.PendingImageDeletionService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PendingImageDeletionScheduler {

    private final PendingImageDeletionService pendingImageDeletionService;

    public PendingImageDeletionScheduler(PendingImageDeletionService pendingImageDeletionService) {
        this.pendingImageDeletionService = pendingImageDeletionService;
    }

    @Scheduled(initialDelayString = "${app.images.pending-deletion-cleanup.initial-delay}",
            fixedDelayString = "${app.images.pending-deletion-cleanup.fixed-delay}")
    public void run() {
        pendingImageDeletionService.cleanup();
    }
}
