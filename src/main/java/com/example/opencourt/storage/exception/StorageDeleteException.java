package com.example.opencourt.storage.exception;

public class StorageDeleteException extends StorageException {
    public StorageDeleteException(String message) {
        super(message);
    }

    public StorageDeleteException(Throwable cause) {
        super(cause);
    }
}
