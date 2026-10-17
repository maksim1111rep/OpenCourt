package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PendingImageDeletionServiceTest {

    @Mock
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    @Mock
    private PendingImageDeletionProcessor pendingImageDeletionProcessor;

    @InjectMocks
    private PendingImageDeletionService pendingImageDeletionService;

    @Test
    public void shouldProcessEveryPendingImageDeletionWhenCleanup() {
        PendingImageDeletionEntity pendingImageDeletionEntity1 = new PendingImageDeletionEntity("photo1.jpg");
        PendingImageDeletionEntity pendingImageDeletionEntity2 = new PendingImageDeletionEntity("photo2.png");
        List<PendingImageDeletionEntity> pendingImageDeletions =
                List.of(pendingImageDeletionEntity1, pendingImageDeletionEntity2);

        when(pendingImageDeletionRepository.findFirst50ByOrderByCreatedAtDesc())
                .thenReturn(pendingImageDeletions);

        assertDoesNotThrow(() -> pendingImageDeletionService.cleanup());

        verify(pendingImageDeletionRepository).findFirst50ByOrderByCreatedAtDesc();
        verify(pendingImageDeletionProcessor).process(same(pendingImageDeletionEntity1));
        verify(pendingImageDeletionProcessor).process(same(pendingImageDeletionEntity2));
        verifyNoMoreInteractions(pendingImageDeletionRepository, pendingImageDeletionProcessor);
    }

    @Test
    public void shouldSuppressExceptionWhenPendingImageDeletionProcessingFails() {
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity("photo.jpg");
        List<PendingImageDeletionEntity> pendingImageDeletions = List.of(pendingImageDeletionEntity);
        RuntimeException processingException = new RuntimeException("Test exception");

        when(pendingImageDeletionRepository.findFirst50ByOrderByCreatedAtDesc())
                .thenReturn(pendingImageDeletions);
        doThrow(processingException).when(pendingImageDeletionProcessor)
                .process(same(pendingImageDeletionEntity));

        assertDoesNotThrow(() -> pendingImageDeletionService.cleanup());

        verify(pendingImageDeletionRepository).findFirst50ByOrderByCreatedAtDesc();
        verify(pendingImageDeletionProcessor).process(same(pendingImageDeletionEntity));
        verifyNoMoreInteractions(pendingImageDeletionRepository, pendingImageDeletionProcessor);
    }

    @Test
    public void shouldContinueProcessingPendingImageDeletionsWhenProcessingFails() {
        PendingImageDeletionEntity failedPendingImageDeletion = new PendingImageDeletionEntity("photo1.jpg");
        PendingImageDeletionEntity successfulPendingImageDeletion = new PendingImageDeletionEntity("photo2.png");
        List<PendingImageDeletionEntity> pendingImageDeletions =
                List.of(failedPendingImageDeletion, successfulPendingImageDeletion);
        RuntimeException processingException = new RuntimeException("Test exception");

        when(pendingImageDeletionRepository.findFirst50ByOrderByCreatedAtDesc())
                .thenReturn(pendingImageDeletions);
        doThrow(processingException).when(pendingImageDeletionProcessor)
                .process(same(failedPendingImageDeletion));

        assertDoesNotThrow(() -> pendingImageDeletionService.cleanup());

        verify(pendingImageDeletionRepository).findFirst50ByOrderByCreatedAtDesc();
        InOrder processingOrder = inOrder(pendingImageDeletionProcessor);
        processingOrder.verify(pendingImageDeletionProcessor).process(same(failedPendingImageDeletion));
        processingOrder.verify(pendingImageDeletionProcessor).process(same(successfulPendingImageDeletion));
        verifyNoMoreInteractions(pendingImageDeletionRepository, pendingImageDeletionProcessor);
    }
}
