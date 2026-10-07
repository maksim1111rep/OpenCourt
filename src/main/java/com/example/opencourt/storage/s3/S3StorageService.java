package com.example.opencourt.storage.s3;

import com.example.opencourt.storage.StorageService;
import com.example.opencourt.storage.exception.StorageDeleteException;
import com.example.opencourt.storage.exception.StorageGetObjectException;
import com.example.opencourt.storage.exception.StorageUploadException;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.time.Instant;
import java.util.Optional;

@Service
public class S3StorageService implements StorageService {
    private final S3Client s3Client;
    private final String bucket;

    public S3StorageService(S3Client s3Client,
                            S3Properties properties) {
        this.s3Client = s3Client;
        this.bucket = properties.bucket();
    }

    @Override
    public void upload(byte[] file, String objectKey, String contentType) {
        try {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .contentType(contentType)
                            .contentLength(Long.valueOf(file.length))
                            .build(),
                    RequestBody.fromBytes(file));
        } catch (SdkException e) {
            throw new StorageUploadException(e);
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            s3Client.deleteObject(
                    DeleteObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .build());
        } catch (SdkException e) {
            throw new StorageDeleteException(e);
        }
    }

    @Override
    public Optional<Instant> getLastModificationTime(String objectKey) {
        HeadObjectRequest headObjectRequest = HeadObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build();
        try {
            HeadObjectResponse headObjectResponse = s3Client.headObject(headObjectRequest);
            return Optional.ofNullable(headObjectResponse.lastModified());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (SdkException e) {
            throw new StorageGetObjectException(e);
        }
    }
}
