package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.upload.PhotoUpload;
import com.example.opencourt.sportscenters.validation.ImageValidator;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.storage.exception.StorageUploadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ImageServiceTest {
    @Mock
    private StorageService storageService;

    @Mock
    private ImageValidator imageValidator;

    @InjectMocks
    private ImageService imageService;

    @Test
    public void shouldUploadImageWhenAllGood() {
        String name = "image", mimeType = "image/jpeg";
        byte[] file = new byte[] {1, 2, 3, 4, 5};
        PhotoUpload photoUpload = new PhotoUpload(name, mimeType, file);

        when(imageValidator.validate(file)).thenReturn(mimeType);
        assertDoesNotThrow(() -> imageService.upload(photoUpload));

        verify(imageValidator).validate(file);
        verify(storageService).upload(same(file), same(name), same(mimeType));
        verifyNoMoreInteractions(imageValidator, storageService);
    }

    @Test
    public void shouldDeleteImageWhenAllGood() {
        String imageKey = "key";

        assertDoesNotThrow(() -> imageService.delete(imageKey));

        verify(storageService).delete(same(imageKey));
        verifyNoMoreInteractions(storageService, imageValidator);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenStatedMimeTypeNotEqualsToRealMimeType() {
        String name = "image", statedMimeType = "image/jpeg", realMimeType = "image/png";
        byte[] file = new byte[] {1, 2, 3, 4, 5};
        PhotoUpload photoUpload = new PhotoUpload(name, statedMimeType, file);

        when(imageValidator.validate(file)).thenReturn(realMimeType);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageService.upload(photoUpload));
        assertEquals("Stated file type not equals to real file type", exception.getMessage());
        verify(imageValidator).validate(file);
        verifyNoMoreInteractions(imageValidator);
        verifyNoMoreInteractions(storageService);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenImageKeyIsNull() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageService.delete(null));
        assertEquals("Image object key must not be null", exception.getMessage());
        verifyNoMoreInteractions(imageValidator, storageService);
    }

    @Test
    public void shouldPropagateExceptionAndNotUploadWhenValidationFails() {
        String name = "image", mimeType = "image/jpeg";
        byte[] file = new byte[] {1, 2, 3, 4, 5};
        PhotoUpload photoUpload = new PhotoUpload(name, mimeType, file);
        IllegalArgumentException originalException = new IllegalArgumentException("Validation failed");

        when(imageValidator.validate(file)).thenThrow(originalException);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageService.upload(photoUpload));

        assertSame(originalException, exception);
        verify(imageValidator).validate(same(file));
        verifyNoInteractions(storageService);
        verifyNoMoreInteractions(imageValidator);
    }

    @Test
    public void shouldPropagateStorageExceptionWhenUploadFails() {
        String name = "image", mimeType = "image/jpeg";
        byte[] file = new byte[] {1, 2, 3, 4, 5};
        PhotoUpload photoUpload = new PhotoUpload(name, mimeType, file);
        StorageUploadException originalException = new StorageUploadException("Upload failed");

        when(imageValidator.validate(file)).thenReturn(mimeType);
        doThrow(originalException).when(storageService).upload(same(file), same(name), same(mimeType));

        StorageUploadException exception = assertThrows(
                StorageUploadException.class, () -> imageService.upload(photoUpload));

        assertSame(originalException, exception);
        verify(imageValidator).validate(same(file));
        verify(storageService).upload(same(file), same(name), same(mimeType));
        verifyNoMoreInteractions(imageValidator, storageService);
    }

    @Test
    public void shouldReturnLastModificationTimeWhenStorageReturnsTime() {
        String imageKey = "key";
        Instant lastModificationTime = Instant.ofEpochMilli(1000);

        when(storageService.getLastModificationTime(imageKey)).thenReturn(Optional.of(lastModificationTime));

        Optional<Instant> returnedLastModificationTime =
                assertDoesNotThrow(() -> imageService.getLastModificationTime(imageKey));

        verify(storageService).getLastModificationTime(imageKey);

        assertTrue(returnedLastModificationTime.isPresent());
        assertEquals(lastModificationTime, returnedLastModificationTime.get());
    }

    @Test
    public void shouldReturnEmptyOptionalWhenStorageReturnsEmpty() {
        String imageKey = "key";

        when(storageService.getLastModificationTime(imageKey)).thenReturn(Optional.empty());

        Optional<Instant> returnedLastModificationTime = assertDoesNotThrow(
                () -> imageService.getLastModificationTime(imageKey));

        verify(storageService).getLastModificationTime(imageKey);

        assertTrue(returnedLastModificationTime.isEmpty());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullKey() {
        String imageKey = null;

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageService.getLastModificationTime(imageKey));
        assertEquals("Image object key must not be null", exception.getMessage());
    }
}
