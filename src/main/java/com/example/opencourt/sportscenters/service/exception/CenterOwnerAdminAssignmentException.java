package com.example.opencourt.sportscenters.service.exception;

public class CenterOwnerAdminAssignmentException extends RuntimeException {

    public CenterOwnerAdminAssignmentException() {
        super("Sports center owner cannot be assigned as an administrator of their own center");
    }
}
