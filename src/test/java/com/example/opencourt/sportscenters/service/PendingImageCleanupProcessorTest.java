package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class PendingImageCleanupProcessorTest {

    private final Duration pendingUploadMaxAge = Duration.ofMinutes(10);

    @Mock
    private ImageService imageService;

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private PendingImageUploadRepository pendingImageUploadRepository;

    private PendingImageCleanupProcessor pendingImageCleanupProcessor;

    @BeforeEach
    public void setUp() {
        pendingImageCleanupProcessor = new PendingImageCleanupProcessor(imageService, photoRepository,
                pendingImageUploadRepository, pendingUploadMaxAge);
    }

    @Test
    public void shouldDeletePendingImageUploadRecordWhenPhotoRecordAndImageExist() {
        String imageKey = "image.jpg";
        Instant lastModificationTime = Instant.now();
        PhotoEntity photoEntity = new PhotoEntity();
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.of(photoEntity));

        assertDoesNotThrow(() -> pendingImageCleanupProcessor.process(pendingImageUploadEntity));

        verify(imageService).getLastModificationTime(imageKey);
        verify(photoRepository).findByName(imageKey);
        verify(pendingImageUploadRepository).delete(same(pendingImageUploadEntity));
        verify(imageService, never()).delete(anyString());
    }

    @Test
    public void shouldNotDeleteFreshUnreferencedImageWhenImageAgeIsNineMinutesAndFiftyNineSeconds() {
        String imageKey = "image.jpg";
        Instant lastModificationTime = Instant.now().minus(Duration.ofMinutes(9).plusSeconds(59));
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> pendingImageCleanupProcessor.process(pendingImageUploadEntity));

        verify(imageService).getLastModificationTime(imageKey);
        verify(photoRepository).findByName(imageKey);
        verify(imageService, never()).delete(anyString());
        verifyNoInteractions(pendingImageUploadRepository);
    }

    @Test
    public void shouldDeleteStaleUnreferencedImageAndPendingRecordWhenImageIsOlderThanTenMinutes() {
        String imageKey = "image.jpg";
        Instant lastModificationTime = Instant.now().minus(Duration.ofMinutes(10).plusSeconds(1));
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());

        pendingImageCleanupProcessor.process(pendingImageUploadEntity);

        verify(imageService).getLastModificationTime(imageKey);
        verify(photoRepository).findByName(imageKey);
        InOrder deletionOrder = inOrder(imageService, pendingImageUploadRepository);
        deletionOrder.verify(imageService).delete(imageKey);
        deletionOrder.verify(pendingImageUploadRepository).delete(same(pendingImageUploadEntity));
    }

    @Test
    public void shouldNotDeletePendingImageUploadRecordWhenPhotoRecordExistsButImageIsMissing() {
        String imageKey = "image.jpg";
        PhotoEntity photoEntity = new PhotoEntity();
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.of(photoEntity));

        pendingImageCleanupProcessor.process(pendingImageUploadEntity);

        verify(imageService).getLastModificationTime(imageKey);
        verify(photoRepository).findByName(imageKey);
        verify(imageService, never()).delete(anyString());
        verifyNoInteractions(pendingImageUploadRepository);
    }

    @Test
    public void shouldDeletePendingImageUploadRecordWhenPhotoRecordAndImageAreMissing() {
        String imageKey = "image.jpg";
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageUploadEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(10).plusSeconds(1)));

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());

        pendingImageCleanupProcessor.process(pendingImageUploadEntity);

        verify(imageService).getLastModificationTime(imageKey);
        verify(photoRepository).findByName(imageKey);
        verify(pendingImageUploadRepository).delete(same(pendingImageUploadEntity));
        verify(imageService, never()).delete(anyString());
    }

    @Test
    public void shouldKeepFreshPendingImageUploadRecordWhenPhotoRecordAndImageAreMissing() {
        String imageKey = "image.jpg";
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageUploadEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(9)));

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());

        pendingImageCleanupProcessor.process(pendingImageUploadEntity);

        verify(imageService).getLastModificationTime(imageKey);
        verify(photoRepository).findByName(imageKey);
        verifyNoInteractions(pendingImageUploadRepository);
        verify(imageService, never()).delete(anyString());
    }

    @Test
    public void shouldSuppressExceptionWhenPendingImageUploadRecordDeletionFails() {
        String imageKey = "image.jpg";
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageUploadEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(10).plusSeconds(1)));
        RuntimeException deletionException = new RuntimeException("Pending image upload deletion failed");

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        doThrow(deletionException).when(pendingImageUploadRepository).delete(same(pendingImageUploadEntity));

        assertDoesNotThrow(() -> pendingImageCleanupProcessor.process(pendingImageUploadEntity));

        verify(pendingImageUploadRepository).delete(same(pendingImageUploadEntity));
    }

    @Test
    public void shouldSuppressImageDeletionExceptionAndKeepPendingImageUploadRecord() {
        String imageKey = "image.jpg";
        Instant lastModificationTime = Instant.now().minus(Duration.ofMinutes(10).plusSeconds(1));
        PendingImageUploadEntity pendingImageUploadEntity = new PendingImageUploadEntity(imageKey);
        RuntimeException deletionException = new RuntimeException("Image deletion failed");

        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        doThrow(deletionException).when(imageService).delete(imageKey);

        assertDoesNotThrow(() -> pendingImageCleanupProcessor.process(pendingImageUploadEntity));

        verify(imageService).delete(imageKey);
        verifyNoInteractions(pendingImageUploadRepository);
    }
}
