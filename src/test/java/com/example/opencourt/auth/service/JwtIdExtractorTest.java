package com.example.opencourt.auth.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class JwtIdExtractorTest {

    private final JwtIdExtractor jwtIdExtractor = new JwtIdExtractor();

    @Test
    public void shouldReturnUserIdWhenSubjectIsValid() {
        Jwt jwt = jwt("5000000000", 10L);
        long expectedUserId = 5_000_000_000L;

        long userId = assertDoesNotThrow(() -> jwtIdExtractor.extractUserId(jwt));

        assertEquals(expectedUserId, userId);
    }

    @Test
    public void shouldReturnSessionIdWhenClaimContainsNumber() {
        Jwt jwt = jwt("5", 5_000_000_000L);
        long expectedSessionId = 5_000_000_000L;

        long sessionId = assertDoesNotThrow(() -> jwtIdExtractor.extractSessionId(jwt));

        assertEquals(expectedSessionId, sessionId);
    }

    @ParameterizedTest
    @NullSource
    @EmptySource
    @ValueSource(strings = {" ", "abc", "9223372036854775808"})
    public void shouldRejectTokenWhenSubjectIsNotValidUserId(String subject) {
        Jwt jwt = jwt(subject, 10L);
        String expectedMessage = "Invalid access token subject - subject is must be a number";

        InvalidBearerTokenException exception =
                assertThrows(InvalidBearerTokenException.class, () -> jwtIdExtractor.extractUserId(jwt));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @ParameterizedTest
    @NullSource
    @EmptySource
    @ValueSource(strings = {" ", "abc", "9223372036854775808"})
    public void shouldRejectTokenWhenClaimIsNotValidSessionId(String sessionId) {
        Jwt jwt = jwt("5", sessionId);
        String expectedMessage = "Access token session ID must be an integer";

        InvalidBearerTokenException exception =
                assertThrows(InvalidBearerTokenException.class, () -> jwtIdExtractor.extractSessionId(jwt));

        assertEquals(expectedMessage, exception.getMessage());
    }

    private Jwt jwt(String subject, Object sessionId) {
        Jwt.Builder builder = Jwt.withTokenValue("access-token")
                .header("alg", "HS256")
                .claim("iss", "opencourt");
        if (subject != null) {
            builder.subject(subject);
        }
        if (sessionId != null) {
            builder.claim("sessionId", sessionId);
        }
        return builder.build();
    }
}
