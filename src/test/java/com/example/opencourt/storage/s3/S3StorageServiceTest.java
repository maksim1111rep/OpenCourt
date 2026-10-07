package com.example.opencourt.storage.s3;

import com.example.opencourt.storage.exception.StorageDeleteException;
import com.example.opencourt.storage.exception.StorageGetObjectException;
import com.example.opencourt.storage.exception.StorageUploadException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.exception.SdkServiceException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class S3StorageServiceTest {
    @Mock
    private S3Client s3Client;

    private S3Properties s3Properties;

    private S3StorageService s3StorageService;

    @BeforeEach
    public void setup() {
        s3Properties = new S3Properties(
                "ru-test-1",
                URI.create("https://test.ru"),
                "test-images");
        s3StorageService = new S3StorageService(s3Client, s3Properties);
    }

    @Test
    public void shouldUploadFileWhenAllGood() throws IOException {
        byte[] bytes = new byte[] {1, 2, 3, 4, 5};
        String objectKey = "test/123";
        String contentType = "image/jpeg";

        assertDoesNotThrow(() -> s3StorageService.upload(bytes, objectKey, contentType));
        ArgumentCaptor<PutObjectRequest> requestCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        ArgumentCaptor<RequestBody> requestBodyCaptor = ArgumentCaptor.forClass(RequestBody.class);

        verify(s3Client).putObject(requestCaptor.capture(), requestBodyCaptor.capture());

        PutObjectRequest capturedRequest = requestCaptor.getValue();
        RequestBody capturedRequestBody = requestBodyCaptor.getValue();
        assertEquals(s3Properties.bucket(), capturedRequest.bucket());
        assertEquals(objectKey,  capturedRequest.key());
        assertEquals(contentType, capturedRequest.contentType());
        assertEquals(bytes.length, capturedRequest.contentLength());
        assertArrayEquals(bytes, capturedRequestBody.contentStreamProvider().newStream().readAllBytes());
    }

    @Test
    public void shouldDeleteFileWhenAllGood() {
        String objectKey = "test/123";
        assertDoesNotThrow(() -> s3StorageService.delete(objectKey));
        ArgumentCaptor<DeleteObjectRequest> requestCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);

        verify(s3Client).deleteObject(requestCaptor.capture());
        DeleteObjectRequest capturedRequest = requestCaptor.getValue();
        assertEquals(s3Properties.bucket(), capturedRequest.bucket());
        assertEquals(objectKey, capturedRequest.key());
    }

    @Test
    public void shouldThrowStorageUploadExceptionWhenCatchSdkException() {
        byte[] bytes = new byte[] {1, 2, 3, 4, 5};
        String objectKey = "test/123";
        String contentType = "image/jpeg";

        SdkServiceException originalException = S3Exception.builder().message("exception").build();
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(originalException);
        StorageUploadException exception = assertThrows(
                StorageUploadException.class, () -> s3StorageService.upload(bytes, objectKey, contentType));
        assertEquals(originalException, exception.getCause());
    }

    @Test
    public void shouldThrowStorageDeleteExceptionWhenCatchSdkException() {
        String objectKey = "test/123";

        SdkServiceException originalException = S3Exception.builder().message("exception").build();
        when(s3Client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(originalException);

        StorageDeleteException exception = assertThrows(
                StorageDeleteException.class, () -> s3StorageService.delete(objectKey));
        assertEquals(originalException, exception.getCause());
    }

    @Test
    public void shouldReturnLastModificationTimeWhenAllGood() {
        String objectKey = "test/123";
        Instant lastModificationTime = Instant.ofEpochMilli(1000);
        HeadObjectResponse headObjectResponse = HeadObjectResponse.builder().lastModified(lastModificationTime).build();
        ArgumentCaptor<HeadObjectRequest> requestCaptor = ArgumentCaptor.forClass(HeadObjectRequest.class);

        when(s3Client.headObject(any(HeadObjectRequest.class))).thenReturn(headObjectResponse);

        Optional<Instant> returnedLastModificationTime = assertDoesNotThrow(
                () -> s3StorageService.getLastModificationTime(objectKey));

        verify(s3Client).headObject(requestCaptor.capture());
        verifyNoMoreInteractions(s3Client);

        HeadObjectRequest capturedRequest = requestCaptor.getValue();
        assertEquals(s3Properties.bucket(), capturedRequest.bucket());
        assertEquals(objectKey, capturedRequest.key());
        assertTrue(returnedLastModificationTime.isPresent());
        assertEquals(lastModificationTime, returnedLastModificationTime.get());
    }

    @Test
    public void shouldThrowStorageGetObjectExceptionWhenCatchSdkException() {
        String objectKey = "test/123";
        SdkServiceException originalException = S3Exception.builder().message("exception").build();

        when(s3Client.headObject(any(HeadObjectRequest.class))).thenThrow(originalException);

        StorageGetObjectException exception = assertThrows(
                StorageGetObjectException.class, () -> s3StorageService.getLastModificationTime(objectKey));
        assertEquals(originalException, exception.getCause());
    }

    @Test
    public void shouldReturnEmptyOptionalTimeWhenObjectNotFound() {
        String objectKey = "test/123";
        NoSuchKeyException originalException = NoSuchKeyException
                .builder().message(String.format("Object not found: %s",  objectKey)).build();

        when(s3Client.headObject(any(HeadObjectRequest.class))).thenThrow(originalException);

        Optional<Instant> returnedLastModificationTime = assertDoesNotThrow(
                () -> s3StorageService.getLastModificationTime(objectKey));
        verify(s3Client).headObject(any(HeadObjectRequest.class));
        assertEquals(Optional.empty(), returnedLastModificationTime);
    }
}
