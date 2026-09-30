package com.example.opencourt.storage.exception;

public class StorageUploadException extends StorageException {
    public StorageUploadException(String message) {
        super(message);
    }

    public StorageUploadException(Throwable cause) {
        super(cause);
    }
}
