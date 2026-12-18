package com.example.opencourt.auth.service;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

@Component
public class JwtIdExtractor {

    public long extractUserId(Jwt jwt) {
        return parseId(jwt.getSubject(), "Invalid access token subject - subject is must be a number");
    }

    public long extractSessionId(Jwt jwt) {
        return parseId(jwt.getClaimAsString("sessionId"), "Access token session ID must be an integer");
    }

    private long parseId(String value, String errorMessage) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException(errorMessage);
        }
    }
}
