package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class PendingImageDeletionProcessorTest {

    private final Duration pendingDeletionMaxAge = Duration.ofMinutes(10);

    @Mock
    private ImageService imageService;

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    private PendingImageDeletionProcessor pendingImageDeletionProcessor;

    @BeforeEach
    public void setUp() {
        pendingImageDeletionProcessor = new PendingImageDeletionProcessor(imageService, photoRepository,
                pendingImageDeletionRepository, pendingDeletionMaxAge);
    }

    @Test
    public void shouldNotDeleteImageOrPendingRecordWhenPhotoRecordExists() {
        String imageKey = "photo.jpg";
        PhotoEntity photoEntity = new PhotoEntity();
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.of(photoEntity));

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        verify(photoRepository).findByName(imageKey);
        verifyNoInteractions(imageService, pendingImageDeletionRepository);
    }

    @Test
    public void shouldDeletePendingRecordWhenPhotoRecordAndImageAreMissing() {
        String imageKey = "photo.jpg";
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageDeletionEntity, "createdAt", Instant.now());
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        verify(photoRepository).findByName(imageKey);
        verify(imageService).getLastModificationTime(imageKey);
        verify(pendingImageDeletionRepository).delete(same(pendingImageDeletionEntity));
        verify(imageService, never()).delete(anyString());
    }

    @Test
    public void shouldDeleteImageAndPendingRecordWhenTaskIsOlderThanTenMinutes() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now();
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageDeletionEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(11)));
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        verify(photoRepository).findByName(imageKey);
        verify(imageService).getLastModificationTime(imageKey);
        InOrder deletionOrder = inOrder(imageService, pendingImageDeletionRepository);
        deletionOrder.verify(imageService).delete(imageKey);
        deletionOrder.verify(pendingImageDeletionRepository).delete(same(pendingImageDeletionEntity));
    }

    @Test
    public void shouldNotDeleteImageOrPendingRecordWhenTaskIsYoungerThanTenMinutes() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now().minus(Duration.ofDays(1));
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageDeletionEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(9)));
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        verify(photoRepository).findByName(imageKey);
        verify(imageService).getLastModificationTime(imageKey);
        verify(imageService, never()).delete(anyString());
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldKeepPendingRecordAndSuppressExceptionWhenImageDeletionFails() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now();
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageDeletionEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(11)));
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));
        doThrow(deletionException).when(imageService).delete(imageKey);

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        verify(imageService).delete(imageKey);
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldSuppressExceptionWhenPendingRecordDeletionFails() {
        String imageKey = "photo.jpg";
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        RuntimeException deletionException = new RuntimeException("Pending image deletion failed");
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());
        doThrow(deletionException).when(pendingImageDeletionRepository).delete(same(pendingImageDeletionEntity));

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        verify(pendingImageDeletionRepository).delete(same(pendingImageDeletionEntity));
        verify(imageService, never()).delete(anyString());
    }

    @Test
    public void shouldDeleteImageAndSuppressExceptionWhenPendingRecordDeletionFails() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now();
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        ReflectionTestUtils.setField(pendingImageDeletionEntity, "createdAt",
                Instant.now().minus(Duration.ofMinutes(11)));
        RuntimeException deletionException = new RuntimeException("Pending image deletion failed");
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));
        doThrow(deletionException).when(pendingImageDeletionRepository).delete(same(pendingImageDeletionEntity));

        assertDoesNotThrow(() -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        InOrder deletionOrder = inOrder(imageService, pendingImageDeletionRepository);
        deletionOrder.verify(imageService).delete(imageKey);
        deletionOrder.verify(pendingImageDeletionRepository).delete(same(pendingImageDeletionEntity));
    }

    @Test
    public void shouldPropagateExceptionWithoutDeletingWhenPhotoLookupFails() {
        String imageKey = "photo.jpg";
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        RuntimeException expectedException = new RuntimeException("Photo lookup failed");
        when(photoRepository.findByName(imageKey)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        assertSame(expectedException, actualException);
        verifyNoInteractions(imageService, pendingImageDeletionRepository);
    }

    @Test
    public void shouldPropagateExceptionWithoutDeletingWhenStorageLookupFails() {
        String imageKey = "photo.jpg";
        PendingImageDeletionEntity pendingImageDeletionEntity = new PendingImageDeletionEntity(imageKey);
        RuntimeException expectedException = new RuntimeException("Storage lookup failed");
        when(photoRepository.findByName(imageKey)).thenReturn(Optional.empty());
        when(imageService.getLastModificationTime(imageKey)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> pendingImageDeletionProcessor.process(pendingImageDeletionEntity));

        assertSame(expectedException, actualException);
        verify(imageService, never()).delete(anyString());
        verifyNoInteractions(pendingImageDeletionRepository);
    }
}
