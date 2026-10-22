package com.example.opencourt.sportscenters.controller.etag;

public class InvalidEntityTagException extends RuntimeException {

    public InvalidEntityTagException() {
        super("Entity tag must contain one quoted non-negative version");
    }
}
