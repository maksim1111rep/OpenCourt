package com.example.opencourt.sportscenters.courts.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSources;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class PhotoTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullName() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new Photo(UUID.randomUUID(), null));
        assertEquals("Name must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "   ",
            "",
            " ",
            "\n",
            "\r",
            "\n\r\n"
    })
    public void shouldThrowIllegalArgumentExceptionWhenBlankName(String name) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new Photo(UUID.randomUUID(), name));
        assertEquals("Name must not be blank", exception.getMessage());
    }

    @Test
    public void shouldCreateObjectWhenAllGood() {
        assertDoesNotThrow(() -> new Photo(UUID.randomUUID(), "name"));
    }
}
