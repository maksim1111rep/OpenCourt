package com.example.opencourt.sportscenters.controller.request.update;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
public class PatchPhotoRequestTest {
    private static final String IDENTIFIER_PRESENCE_VALIDATION_MESSAGE =
            "Exactly one of ID and Temporary ID must be present";
    private static final String PHOTO_ID_VALIDATION_MESSAGE = "Photo ID must not be null";
    private static final String TEMPORARY_PHOTO_ID_VALIDATION_MESSAGE =
            "Temporary photo ID must not be null";

    @Autowired
    private Validator validator;

    @Test
    public void shouldPassValidationWhenOnlyIdSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(UUID.randomUUID());

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldPassValidationWhenOnlyTemporaryIdSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setTempId(UUID.randomUUID());

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldFailValidationWhenIdentifierNotSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolations(violations, IDENTIFIER_PRESENCE_VALIDATION_MESSAGE);
    }

    @Test
    public void shouldFailValidationWhenBothIdentifiersSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(UUID.randomUUID());
        request.setTempId(UUID.randomUUID());

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolations(violations, IDENTIFIER_PRESENCE_VALIDATION_MESSAGE);
    }

    @Test
    public void shouldFailValidationWhenSpecifiedIdentifierIsNull() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(null);

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolations(violations, PHOTO_ID_VALIDATION_MESSAGE);
    }

    @Test
    public void shouldFailValidationWhenNullIdAndTemporaryIdSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(null);
        request.setTempId(UUID.randomUUID());

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolations(
                violations,
                IDENTIFIER_PRESENCE_VALIDATION_MESSAGE,
                PHOTO_ID_VALIDATION_MESSAGE
        );
    }

    @Test
    public void shouldFailValidationWhenIdAndNullTemporaryIdSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(UUID.randomUUID());
        request.setTempId(null);

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolations(
                violations,
                IDENTIFIER_PRESENCE_VALIDATION_MESSAGE,
                TEMPORARY_PHOTO_ID_VALIDATION_MESSAGE
        );
    }

    private static PatchPhotoRequest createRequestWithPosition() {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setPosition((short) 1);
        return request;
    }

    private static void assertIdentifierViolations(
            Set<ConstraintViolation<PatchPhotoRequest>> violations,
            String... expectedMessages
    ) {
        assertEquals(expectedMessages.length, violations.size());
        Set<String> actualMessages = violations.stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toSet());
        assertEquals(Set.of(expectedMessages), actualMessages);
    }
}
