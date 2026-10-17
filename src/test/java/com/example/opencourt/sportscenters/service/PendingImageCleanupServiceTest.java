package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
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
public class PendingImageCleanupServiceTest {

    @Mock
    private PendingImageUploadRepository pendingImageUploadRepository;

    @Mock
    private PendingImageCleanupProcessor pendingImageCleanupProcessor;

    @InjectMocks
    private PendingImageCleanupService pendingImageCleanupService;

    @Test
    public void shouldProcessEveryPendingImageUploadWhenCleanup() {
        PendingImageUploadEntity pendingImageUploadEntity1 = new PendingImageUploadEntity("photo1.jpg");
        PendingImageUploadEntity pendingImageUploadEntity2 = new PendingImageUploadEntity("photo2.png");
        List<PendingImageUploadEntity> pendingImageUploads =
                List.of(pendingImageUploadEntity1, pendingImageUploadEntity2);

        when(pendingImageUploadRepository.findFirst50ByOrderByCreatedAtDesc())
                .thenReturn(pendingImageUploads);

        assertDoesNotThrow(() -> pendingImageCleanupService.cleanup());

        verify(pendingImageUploadRepository).findFirst50ByOrderByCreatedAtDesc();
        verify(pendingImageCleanupProcessor).process(same(pendingImageUploadEntity1));
        verify(pendingImageCleanupProcessor).process(same(pendingImageUploadEntity2));
        verifyNoMoreInteractions(pendingImageUploadRepository, pendingImageCleanupProcessor);
    }

    @Test
    public void shouldSuppressExceptionWhenPendingImageUploadProcessingFails() {
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity("photo.jpg");
        List<PendingImageUploadEntity> pendingImageUploads = List.of(pendingImageUploadEntity);
        RuntimeException processingException = new RuntimeException("Test exception");

        when(pendingImageUploadRepository.findFirst50ByOrderByCreatedAtDesc())
                .thenReturn(pendingImageUploads);
        doThrow(processingException).when(pendingImageCleanupProcessor)
                .process(same(pendingImageUploadEntity));

        assertDoesNotThrow(() -> pendingImageCleanupService.cleanup());

        verify(pendingImageUploadRepository).findFirst50ByOrderByCreatedAtDesc();
        verify(pendingImageCleanupProcessor).process(same(pendingImageUploadEntity));
        verifyNoMoreInteractions(pendingImageUploadRepository, pendingImageCleanupProcessor);
    }

    @Test
    public void shouldContinueProcessingPendingImageUploadsWhenProcessingFails() {
        PendingImageUploadEntity failedPendingImageUpload = new PendingImageUploadEntity("photo1.jpg");
        PendingImageUploadEntity successfulPendingImageUpload = new PendingImageUploadEntity("photo2.png");
        List<PendingImageUploadEntity> pendingImageUploads =
                List.of(failedPendingImageUpload, successfulPendingImageUpload);
        RuntimeException processingException = new RuntimeException("Test exception");

        when(pendingImageUploadRepository.findFirst50ByOrderByCreatedAtDesc())
                .thenReturn(pendingImageUploads);
        doThrow(processingException).when(pendingImageCleanupProcessor)
                .process(same(failedPendingImageUpload));

        assertDoesNotThrow(() -> pendingImageCleanupService.cleanup());

        verify(pendingImageUploadRepository).findFirst50ByOrderByCreatedAtDesc();
        InOrder processingOrder = inOrder(pendingImageCleanupProcessor);
        processingOrder.verify(pendingImageCleanupProcessor).process(same(failedPendingImageUpload));
        processingOrder.verify(pendingImageCleanupProcessor).process(same(successfulPendingImageUpload));
        verifyNoMoreInteractions(pendingImageUploadRepository, pendingImageCleanupProcessor);
    }
}
