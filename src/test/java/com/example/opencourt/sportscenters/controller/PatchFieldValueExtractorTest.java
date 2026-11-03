package com.example.opencourt.sportscenters.controller;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.example.opencourt.TestValidatorFactory.getValidator;
import static org.junit.jupiter.api.Assertions.*;

public class PatchFieldValueExtractorTest {
    private final Validator validator = getValidator();

    private final static class TestClass {
        private PatchField<@NotNull @NotBlank String> field;
    }

    @Test
    public void shouldPassValidationWhenEmptyPatchField() {
        TestClass testClass = new TestClass();
        testClass.field = PatchField.empty();

        Set<ConstraintViolation<TestClass>> exceptions = assertDoesNotThrow(() -> validator.validate(testClass));
        assertEquals(0, exceptions.size());
    }

    @Test
    public void shouldThrowExceptionWhenPatchFieldValueIsNull() {
        TestClass testClass = new TestClass();
        testClass.field = PatchField.of(null);

        Set<ConstraintViolation<TestClass>> exceptions = assertDoesNotThrow(() -> validator.validate(testClass));
        assertEquals(2, exceptions.size());
    }

    @Test
    public void shouldThrowExceptionWhenInvalidValue() {
        TestClass testClass = new TestClass();
        testClass.field = PatchField.of("");

        Set<ConstraintViolation<TestClass>> exceptions = assertDoesNotThrow(() -> validator.validate(testClass));
        assertEquals(1, exceptions.size());
        ConstraintViolation<TestClass> violation = exceptions.iterator().next();
        assertEquals(NotBlank.class, violation.getConstraintDescriptor().getAnnotation().annotationType());
    }

    @Test
    public void shouldPassWhenValidValue() {
        TestClass testClass = new TestClass();
        testClass.field = PatchField.of("good");

        Set<ConstraintViolation<TestClass>> exceptions = assertDoesNotThrow(() -> validator.validate(testClass));
        assertEquals(0, exceptions.size());
    }
}
