package com.example.opencourt.sportscenters.controller.request.update;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PatchPhotoRequestTest {
    private static final String IDENTIFIER_VALIDATION_MESSAGE =
            "Exactly one of ID and Temporary ID must be present and not null";

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    public static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    public static void closeValidatorFactory() {
        validatorFactory.close();
    }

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

        assertIdentifierViolation(violations);
    }

    @Test
    public void shouldFailValidationWhenBothIdentifiersSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(UUID.randomUUID());
        request.setTempId(UUID.randomUUID());

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolation(violations);
    }

    @Test
    public void shouldFailValidationWhenSpecifiedIdentifierIsNull() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(null);

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolation(violations);
    }

    @Test
    public void shouldFailValidationWhenNullIdAndTemporaryIdSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(null);
        request.setTempId(UUID.randomUUID());

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolation(violations);
    }

    @Test
    public void shouldFailValidationWhenIdAndNullTemporaryIdSpecified() {
        PatchPhotoRequest request = createRequestWithPosition();
        request.setId(UUID.randomUUID());
        request.setTempId(null);

        Set<ConstraintViolation<PatchPhotoRequest>> violations = validator.validate(request);

        assertIdentifierViolation(violations);
    }

    private static PatchPhotoRequest createRequestWithPosition() {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setPosition((short) 1);
        return request;
    }

    private static void assertIdentifierViolation(Set<ConstraintViolation<PatchPhotoRequest>> violations) {
        assertEquals(1, violations.size());
        assertEquals(IDENTIFIER_VALIDATION_MESSAGE, violations.iterator().next().getMessage());
    }
}
