package com.example.opencourt.storage.exception;

public class StorageGetObjectException extends StorageException {
    public StorageGetObjectException(String message) {
        super(message);
    }

    public StorageGetObjectException(Throwable cause) {
        super(cause);
    }
}
