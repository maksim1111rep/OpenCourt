package com.example.opencourt.sportscenters.controller.request.update;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class PatchCourtsRequestTest {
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
    public void shouldInitializeOperationListsAsEmpty() {
        PatchCourtsRequest request = new PatchCourtsRequest();

        assertEquals(List.of(), request.getCreate());
        assertEquals(List.of(), request.getUpdate());
        assertEquals(List.of(), request.getDelete());
    }

    @Test
    public void shouldCopyDeleteListWhenSet() {
        UUID courtId = UUID.randomUUID();
        List<UUID> source = new ArrayList<>(List.of(courtId));
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setDelete(source);

        source.add(UUID.randomUUID());

        assertEquals(List.of(courtId), request.getDelete());
    }

    @Test
    public void shouldReturnUnmodifiableDeleteList() {
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setDelete(List.of(UUID.randomUUID()));

        assertThrows(UnsupportedOperationException.class, () -> request.getDelete().add(UUID.randomUUID()));
    }

    @Test
    public void shouldFailValidationWhenDeleteListIsNull() {
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setDelete(null);

        Set<ConstraintViolation<PatchCourtsRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "List of court IDs to delete must not be null");
    }

    @Test
    public void shouldFailValidationWhenDeleteListContainsNull() {
        List<UUID> delete = new ArrayList<>();
        delete.add(null);
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setDelete(delete);

        Set<ConstraintViolation<PatchCourtsRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "Court ID to delete must not be null");
    }

    @Test
    public void shouldValidateNestedUpdateCourtRequest() {
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setUpdate(List.of(new UpdateCourtRequest()));

        Set<ConstraintViolation<PatchCourtsRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "ID must not be null");
    }

    private static void assertSingleViolation(
            Set<ConstraintViolation<PatchCourtsRequest>> violations,
            String expectedMessage
    ) {
        assertEquals(1, violations.size());
        assertEquals(expectedMessage, violations.iterator().next().getMessage());
    }
}
