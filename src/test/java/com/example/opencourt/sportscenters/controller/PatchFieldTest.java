package com.example.opencourt.sportscenters.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.boot.test.json.JacksonTester;

import java.io.IOException;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

@JsonTest
public class PatchFieldTest {
    private static final class TestType {
        private final String value;

        public TestType(String value) {
            this.value = value;
        }
    }

    private static final class TestClassWithField {
        private PatchField<TestType> field = PatchField.empty();

        public TestClassWithField() {}

        public void setField(TestType value) {
            field = PatchField.of(value);
        }
    }

    @Autowired
    private JacksonTester<TestClassWithField> jacksonTester;

    @Test
    public void shouldCreateFieldWithFalsePresentWhenEmptyRequest() throws IOException {
        String jsonBody = "{}";

        assertTrue(jacksonTester.parse(jsonBody).getObject().field.isEmpty());
    }

    @Test
    public void shouldCreateFieldWithTruePresentAndNullValueWhenNullInRequest() {
        String jsonBody = "{\"field\": null}";

        PatchField<TestType> patchField = assertDoesNotThrow(() -> jacksonTester.parse(jsonBody).getObject().field);
        assertTrue(patchField.isPresent());
        assertEquals(null, patchField.getValue());
    }

    @Test
    public void shouldCreateFieldWithTruePresentAndRealValueWhenValueInRequest() {
        String value = "value";
        String jsonBody = "{\"field\": \"" + value + "\"}";

        PatchField<TestType> patchField = assertDoesNotThrow(() -> jacksonTester.parse(jsonBody).getObject().field);
        assertTrue(patchField.isPresent());
        assertEquals(value, patchField.getValue().value);
    }

    @Test
    public void shouldThrowNoSuchElementExceptionWhenGetsValueFromEmptyField() throws IOException {
        PatchField<TestType> patchField = PatchField.empty();

        NoSuchElementException exception = assertThrows(NoSuchElementException.class, patchField::getValue);
        assertEquals("Patch field is not present", exception.getMessage());
    }
}
