package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.sportscenters.upload.PhotoUpload;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PhotoCoordinatorTest {

    @Mock
    private ImageService imageService;

    @Mock
    private PendingImageUploadRepository pendingImageUploadRepository;

    @Mock
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    @InjectMocks
    private PhotoCoordinator photoCoordinator;

    @Test
    public void shouldUploadPhotosAndReturnImageKeysWhenDataIsValid() throws IOException {
        UUID tempId1 = UUID.randomUUID();
        UUID tempId2 = UUID.randomUUID();
        byte[] photoBytes1 = new byte[]{1, 2, 3};
        byte[] photoBytes2 = new byte[]{4, 5, 6};
        MultipartFile photoFile1 = photoFile(photoBytes1);
        MultipartFile photoFile2 = photoFile(photoBytes2);
        PreparedPhotoMetadata metadata1 = new PreparedPhotoMetadata("photo1.jpg", "image/jpeg", 3L);
        PreparedPhotoMetadata metadata2 = new PreparedPhotoMetadata("photo2.png", "image/png", 3L);
        Map<UUID, MultipartFile> files = linkedMap(tempId1, photoFile1, tempId2, photoFile2);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = linkedMap(tempId1, metadata1, tempId2, metadata2);
        ArgumentCaptor<PendingImageUploadEntity> pendingUploadCaptor =
                ArgumentCaptor.forClass(PendingImageUploadEntity.class);
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);

        List<String> result = assertDoesNotThrow(() -> photoCoordinator.upload(files, metadataByTempId));

        assertEquals(Set.of(metadata1.name(), metadata2.name()), new HashSet<>(result));
        verify(pendingImageUploadRepository, times(2)).save(pendingUploadCaptor.capture());
        verify(imageService, times(2)).upload(photoUploadCaptor.capture());
        assertEquals(Set.of(metadata1.name(), metadata2.name()), loadingImageKeys(pendingUploadCaptor.getAllValues()));
        PhotoUpload photoUpload1 = photoUploadByName(photoUploadCaptor.getAllValues(), metadata1.name());
        PhotoUpload photoUpload2 = photoUploadByName(photoUploadCaptor.getAllValues(), metadata2.name());
        assertPhotoUpload(metadata1, photoBytes1, photoUpload1);
        assertPhotoUpload(metadata2, photoBytes2, photoUpload2);
        verifyTaskSavedBeforeUpload(metadata1.name());
        verifyTaskSavedBeforeUpload(metadata2.name());
        verify(photoFile1).getBytes();
        verify(photoFile2).getBytes();
        verifyNoMoreInteractions(photoFile1, photoFile2, pendingImageUploadRepository, imageService);
    }

    @Test
    public void shouldReturnEmptyListWhenNoPhotosToUploadProvided() {
        List<String> result = assertDoesNotThrow(() -> photoCoordinator.upload(Map.of(), Map.of()));

        assertEquals(List.of(), result);
        verifyNoInteractions(imageService, pendingImageUploadRepository);
    }

    @Test
    public void shouldCompensatePreviousUploadWhenNextPhotoReadingFails() throws IOException {
        UUID tempId1 = UUID.randomUUID();
        UUID tempId2 = UUID.randomUUID();
        byte[] photoBytes1 = new byte[]{1, 2, 3};
        MultipartFile photoFile1 = photoFile(photoBytes1);
        MultipartFile photoFile2 = mock(MultipartFile.class);
        PreparedPhotoMetadata metadata1 = new PreparedPhotoMetadata("photo1.jpg", "image/jpeg", 3L);
        PreparedPhotoMetadata metadata2 = new PreparedPhotoMetadata("photo2.png", "image/png", 3L);
        Map<UUID, MultipartFile> files = linkedMap(tempId1, photoFile1, tempId2, photoFile2);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = linkedMap(tempId1, metadata1, tempId2, metadata2);
        IOException originalException = new IOException("Unable to read photo bytes");
        when(photoFile2.getBytes()).thenThrow(originalException);

        IOException exception = assertThrows(IOException.class,
                () -> photoCoordinator.upload(files, metadataByTempId));

        assertSame(originalException, exception);
        InOrder operationOrder = inOrder(photoFile1, photoFile2, pendingImageUploadRepository, imageService);
        operationOrder.verify(photoFile1).getBytes();
        operationOrder.verify(pendingImageUploadRepository).save(any(PendingImageUploadEntity.class));
        operationOrder.verify(imageService).upload(any(PhotoUpload.class));
        operationOrder.verify(photoFile2).getBytes();
        operationOrder.verify(imageService).delete(metadata1.name());
        operationOrder.verify(pendingImageUploadRepository).deleteByLoadingImageKey(metadata1.name());
        verifyNoMoreInteractions(photoFile1, photoFile2, pendingImageUploadRepository, imageService);
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldCompensateAllAttemptedUploadsWhenNextPendingTaskSavingFails() throws IOException {
        UUID tempId1 = UUID.randomUUID();
        UUID tempId2 = UUID.randomUUID();
        PreparedPhotoMetadata metadata1 = new PreparedPhotoMetadata("photo1.jpg", "image/jpeg", 3L);
        PreparedPhotoMetadata metadata2 = new PreparedPhotoMetadata("photo2.png", "image/png", 3L);
        Map<UUID, MultipartFile> files = linkedMap(tempId1, photoFile(new byte[]{1, 2, 3}),
                tempId2, photoFile(new byte[]{4, 5, 6}));
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = linkedMap(tempId1, metadata1, tempId2, metadata2);
        RuntimeException originalException = new RuntimeException("Pending task saving failed");
        when(pendingImageUploadRepository.save(any(PendingImageUploadEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0))
                .thenThrow(originalException);
        ArgumentCaptor<PendingImageUploadEntity> pendingUploadCaptor =
                ArgumentCaptor.forClass(PendingImageUploadEntity.class);
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);
        ArgumentCaptor<String> deletedImageKeyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> deletedTaskKeyCaptor = ArgumentCaptor.forClass(String.class);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> photoCoordinator.upload(files, metadataByTempId));

        assertSame(originalException, exception);
        assertEquals(0, exception.getSuppressed().length);
        verify(pendingImageUploadRepository, times(2)).save(pendingUploadCaptor.capture());
        verify(imageService).upload(photoUploadCaptor.capture());
        assertEquals(metadata1.name(), photoUploadCaptor.getValue().name());
        verify(imageService, times(2)).delete(deletedImageKeyCaptor.capture());
        verify(pendingImageUploadRepository, times(2)).deleteByLoadingImageKey(deletedTaskKeyCaptor.capture());
        Set<String> expectedKeys = Set.of(metadata1.name(), metadata2.name());
        assertEquals(expectedKeys, loadingImageKeys(pendingUploadCaptor.getAllValues()));
        assertEquals(expectedKeys, new HashSet<>(deletedImageKeyCaptor.getAllValues()));
        assertEquals(expectedKeys, new HashSet<>(deletedTaskKeyCaptor.getAllValues()));
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldCompensateAllAttemptedUploadsWhenNextImageUploadFails() throws IOException {
        UUID tempId1 = UUID.randomUUID();
        UUID tempId2 = UUID.randomUUID();
        PreparedPhotoMetadata metadata1 = new PreparedPhotoMetadata("photo1.jpg", "image/jpeg", 3L);
        PreparedPhotoMetadata metadata2 = new PreparedPhotoMetadata("photo2.png", "image/png", 3L);
        Map<UUID, MultipartFile> files = linkedMap(tempId1, photoFile(new byte[]{1, 2, 3}),
                tempId2, photoFile(new byte[]{4, 5, 6}));
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = linkedMap(tempId1, metadata1, tempId2, metadata2);
        RuntimeException originalException = new RuntimeException("Image upload failed");
        doNothing().doThrow(originalException).when(imageService).upload(any(PhotoUpload.class));
        ArgumentCaptor<PendingImageUploadEntity> pendingUploadCaptor =
                ArgumentCaptor.forClass(PendingImageUploadEntity.class);
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);
        ArgumentCaptor<String> deletedImageKeyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> deletedTaskKeyCaptor = ArgumentCaptor.forClass(String.class);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> photoCoordinator.upload(files, metadataByTempId));

        assertSame(originalException, exception);
        assertEquals(0, exception.getSuppressed().length);
        verify(pendingImageUploadRepository, times(2)).save(pendingUploadCaptor.capture());
        verify(imageService, times(2)).upload(photoUploadCaptor.capture());
        verify(imageService, times(2)).delete(deletedImageKeyCaptor.capture());
        verify(pendingImageUploadRepository, times(2)).deleteByLoadingImageKey(deletedTaskKeyCaptor.capture());
        Set<String> expectedKeys = Set.of(metadata1.name(), metadata2.name());
        assertEquals(expectedKeys, loadingImageKeys(pendingUploadCaptor.getAllValues()));
        assertEquals(expectedKeys, photoUploadNames(photoUploadCaptor.getAllValues()));
        assertEquals(expectedKeys, new HashSet<>(deletedImageKeyCaptor.getAllValues()));
        assertEquals(expectedKeys, new HashSet<>(deletedTaskKeyCaptor.getAllValues()));
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldDeleteImagesAndPendingTasksWhenUploadCompensationSucceeds() {
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";
        RuntimeException originalException = new RuntimeException("Sports center saving failed");

        assertDoesNotThrow(() -> photoCoordinator.compensate(List.of(imageKey1, imageKey2), originalException));

        assertEquals(0, originalException.getSuppressed().length);
        InOrder firstImageOrder = inOrder(imageService, pendingImageUploadRepository);
        firstImageOrder.verify(imageService).delete(imageKey1);
        firstImageOrder.verify(pendingImageUploadRepository).deleteByLoadingImageKey(imageKey1);
        InOrder secondImageOrder = inOrder(imageService, pendingImageUploadRepository);
        secondImageOrder.verify(imageService).delete(imageKey2);
        secondImageOrder.verify(pendingImageUploadRepository).deleteByLoadingImageKey(imageKey2);
        verifyNoMoreInteractions(imageService, pendingImageUploadRepository);
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldContinueUploadCompensationAndSuppressExceptionWhenImageDeletionFails() {
        String failedImageKey = "photo1.jpg";
        String successfulImageKey = "photo2.png";
        RuntimeException originalException = new RuntimeException("Sports center saving failed");
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        doThrow(deletionException).when(imageService).delete(failedImageKey);

        assertDoesNotThrow(() -> photoCoordinator.compensate(
                List.of(failedImageKey, successfulImageKey), originalException));

        assertEquals(1, originalException.getSuppressed().length);
        assertSame(deletionException, originalException.getSuppressed()[0]);
        verify(imageService).delete(failedImageKey);
        verify(imageService).delete(successfulImageKey);
        verify(pendingImageUploadRepository, never()).deleteByLoadingImageKey(failedImageKey);
        verify(pendingImageUploadRepository).deleteByLoadingImageKey(successfulImageKey);
        verifyNoMoreInteractions(imageService, pendingImageUploadRepository);
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldContinueUploadCompensationAndSuppressExceptionWhenPendingTaskDeletionFails() {
        String failedImageKey = "photo1.jpg";
        String successfulImageKey = "photo2.png";
        RuntimeException originalException = new RuntimeException("Sports center saving failed");
        RuntimeException deletionException = new RuntimeException("Pending task deletion failed");
        doThrow(deletionException).when(pendingImageUploadRepository).deleteByLoadingImageKey(failedImageKey);

        assertDoesNotThrow(() -> photoCoordinator.compensate(
                List.of(failedImageKey, successfulImageKey), originalException));

        assertEquals(1, originalException.getSuppressed().length);
        assertSame(deletionException, originalException.getSuppressed()[0]);
        verify(imageService).delete(failedImageKey);
        verify(imageService).delete(successfulImageKey);
        verify(pendingImageUploadRepository).deleteByLoadingImageKey(failedImageKey);
        verify(pendingImageUploadRepository).deleteByLoadingImageKey(successfulImageKey);
        verifyNoMoreInteractions(imageService, pendingImageUploadRepository);
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldDeleteAllPendingTasksWhenUploadIsCompleted() {
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";

        assertDoesNotThrow(() -> photoCoordinator.complete(List.of(imageKey1, imageKey2)));

        verify(pendingImageUploadRepository).deleteByLoadingImageKey(imageKey1);
        verify(pendingImageUploadRepository).deleteByLoadingImageKey(imageKey2);
        verifyNoMoreInteractions(pendingImageUploadRepository);
        verifyNoInteractions(imageService, pendingImageDeletionRepository);
    }

    @Test
    public void shouldContinueUploadCompletionWhenPendingTaskDeletionFails() {
        String failedImageKey = "photo1.jpg";
        String successfulImageKey = "photo2.png";
        RuntimeException deletionException = new RuntimeException("Pending task deletion failed");
        doThrow(deletionException).when(pendingImageUploadRepository).deleteByLoadingImageKey(failedImageKey);

        assertDoesNotThrow(() -> photoCoordinator.complete(List.of(failedImageKey, successfulImageKey)));

        verify(pendingImageUploadRepository).deleteByLoadingImageKey(failedImageKey);
        verify(pendingImageUploadRepository).deleteByLoadingImageKey(successfulImageKey);
        verifyNoMoreInteractions(pendingImageUploadRepository);
        verifyNoInteractions(imageService, pendingImageDeletionRepository);
    }

    @Test
    public void shouldDeleteImagesAndPendingDeletionTasks() {
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";

        assertDoesNotThrow(() -> photoCoordinator.delete(List.of(imageKey1, imageKey2)));

        InOrder deletionOrder = inOrder(imageService, pendingImageDeletionRepository);
        deletionOrder.verify(imageService).delete(imageKey1);
        deletionOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey1);
        deletionOrder.verify(imageService).delete(imageKey2);
        deletionOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey2);
        verifyNoMoreInteractions(imageService, pendingImageDeletionRepository);
        verifyNoInteractions(pendingImageUploadRepository);
    }

    @Test
    public void shouldKeepPendingDeletionTaskWhenImageDeletionFails() {
        String imageKey = "photo.jpg";
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        doThrow(deletionException).when(imageService).delete(imageKey);

        assertDoesNotThrow(() -> photoCoordinator.delete(List.of(imageKey)));

        verify(imageService).delete(imageKey);
        verifyNoInteractions(pendingImageDeletionRepository, pendingImageUploadRepository);
    }

    @Test
    public void shouldSuppressExceptionWhenPendingDeletionTaskDeletionFails() {
        String imageKey = "photo.jpg";
        RuntimeException deletionException = new RuntimeException("Pending image deletion failed");
        doThrow(deletionException).when(pendingImageDeletionRepository).deleteByImageKey(imageKey);

        assertDoesNotThrow(() -> photoCoordinator.delete(List.of(imageKey)));

        InOrder deletionOrder = inOrder(imageService, pendingImageDeletionRepository);
        deletionOrder.verify(imageService).delete(imageKey);
        deletionOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey);
        verifyNoInteractions(pendingImageUploadRepository);
    }

    @Test
    public void shouldContinueDeletingWhenImageDeletionFails() {
        String failedImageKey = "photo1.jpg";
        String successfulImageKey = "photo2.png";
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        doThrow(deletionException).when(imageService).delete(failedImageKey);

        assertDoesNotThrow(() -> photoCoordinator.delete(List.of(failedImageKey, successfulImageKey)));

        InOrder deletionOrder = inOrder(imageService, pendingImageDeletionRepository);
        deletionOrder.verify(imageService).delete(failedImageKey);
        deletionOrder.verify(imageService).delete(successfulImageKey);
        deletionOrder.verify(pendingImageDeletionRepository).deleteByImageKey(successfulImageKey);
        verify(pendingImageDeletionRepository, never()).deleteByImageKey(failedImageKey);
        verifyNoInteractions(pendingImageUploadRepository);
    }

    @Test
    public void shouldContinueDeletingWhenPendingDeletionTaskDeletionFails() {
        String failedImageKey = "photo1.jpg";
        String successfulImageKey = "photo2.png";
        RuntimeException deletionException = new RuntimeException("Pending image deletion failed");
        doThrow(deletionException).when(pendingImageDeletionRepository).deleteByImageKey(failedImageKey);

        assertDoesNotThrow(() -> photoCoordinator.delete(List.of(failedImageKey, successfulImageKey)));

        InOrder deletionOrder = inOrder(imageService, pendingImageDeletionRepository);
        deletionOrder.verify(imageService).delete(failedImageKey);
        deletionOrder.verify(pendingImageDeletionRepository).deleteByImageKey(failedImageKey);
        deletionOrder.verify(imageService).delete(successfulImageKey);
        deletionOrder.verify(pendingImageDeletionRepository).deleteByImageKey(successfulImageKey);
        verifyNoInteractions(pendingImageUploadRepository);
    }

    private MultipartFile photoFile(byte[] photoBytes) throws IOException {
        MultipartFile photoFile = mock(MultipartFile.class);
        when(photoFile.getBytes()).thenReturn(photoBytes);
        return photoFile;
    }

    private <T> Map<UUID, T> linkedMap(UUID tempId1, T value1, UUID tempId2, T value2) {
        Map<UUID, T> valuesByTempId = new LinkedHashMap<>();
        valuesByTempId.put(tempId1, value1);
        valuesByTempId.put(tempId2, value2);
        return valuesByTempId;
    }

    private void assertPhotoUpload(PreparedPhotoMetadata metadata, byte[] expectedBytes, PhotoUpload photoUpload) {
        assertEquals(metadata.name(), photoUpload.name());
        assertEquals(metadata.mimeType(), photoUpload.mimeType());
        assertArrayEquals(expectedBytes, photoUpload.file());
    }

    private Set<String> loadingImageKeys(List<PendingImageUploadEntity> pendingUploads) {
        Set<String> loadingImageKeys = new HashSet<>();
        for (PendingImageUploadEntity pendingUpload : pendingUploads) {
            loadingImageKeys.add(pendingUpload.getLoadingImageKey());
        }
        return loadingImageKeys;
    }

    private Set<String> photoUploadNames(List<PhotoUpload> photoUploads) {
        Set<String> photoUploadNames = new HashSet<>();
        for (PhotoUpload photoUpload : photoUploads) {
            photoUploadNames.add(photoUpload.name());
        }
        return photoUploadNames;
    }

    private PhotoUpload photoUploadByName(List<PhotoUpload> photoUploads, String name) {
        return photoUploads.stream()
                .filter(photoUpload -> photoUpload.name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private void verifyTaskSavedBeforeUpload(String imageKey) {
        InOrder operationOrder = inOrder(pendingImageUploadRepository, imageService);
        operationOrder.verify(pendingImageUploadRepository)
                .save(argThat(pendingUpload -> pendingUpload.getLoadingImageKey().equals(imageKey)));
        operationOrder.verify(imageService).upload(argThat(photoUpload -> photoUpload.name().equals(imageKey)));
    }
}
