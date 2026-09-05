package com.example.opencourt.sportscenters.courts.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class PhotoTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullName() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto(null, "image/jpeg", 1024L, (short) 1));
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
                IllegalArgumentException.class,
                () -> createPhoto(name, "image/jpeg", 1024L, (short) 1));
        assertEquals("Name must not be blank", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNameIsLongerThan256Characters() {
        String name = "a".repeat(257);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto(name, "image/jpeg", 1024L, (short) 1));

        assertEquals("Name must not be longer than 256 characters", exception.getMessage());
    }

    @Test
    public void shouldCreatePhotoWhenNameHas256Characters() {
        assertDoesNotThrow(() -> createPhoto("a".repeat(256), "image/jpeg", 1024L, (short) 1));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenMimeTypeIsLongerThan32Characters() {
        String mimeType = "a".repeat(33);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createPhoto("name", mimeType, 1024L, (short) 1));

        assertEquals("MIME type must not be longer than 32 characters", exception.getMessage());
    }

    @Test
    public void shouldCreatePhotoWhenMimeTypeHas32Characters() {
        assertDoesNotThrow(() -> createPhoto("name", "a".repeat(32), 1024L, (short) 1));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenMimeTypeIsNull() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto("name", null, 1024L, (short) 1));

        assertEquals("MIME type must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\n", "\r", "\n\r\n"})
    public void shouldThrowIllegalArgumentExceptionWhenMimeTypeIsBlank(String mimeType) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createPhoto("name", mimeType, 1024L, (short) 1));

        assertEquals("MIME type must not be blank", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenSizeBytesIsNull() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto("name", "image/jpeg", null, (short) 1));

        assertEquals("File size must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    public void shouldThrowIllegalArgumentExceptionWhenSizeBytesIsNotPositive(long sizeBytes) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto("name", "image/jpeg", sizeBytes, (short)1));

        assertEquals("File size must be greater than 0 bytes", exception.getMessage());
    }

    @Test
    public void shouldCreatePhotoWhenSizeBytesIsOne() {
        assertDoesNotThrow(() -> createPhoto("name", "image/jpeg", 1L,  (short) 1));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenPositionIsNull() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto("name", "image/jpeg", 1024L, null));

        assertEquals("Position must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(shorts = {0, 10})
    public void shouldThrowIllegalArgumentExceptionWhenPositionIsOutsideAllowedRange(short position) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createPhoto("name", "image/jpeg", 1024L, position));

        assertEquals("Position must be between 1 and 9", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(shorts = {1, 9})
    public void shouldCreatePhotoWhenPositionIsOnAllowedBoundary(short position) {
        assertDoesNotThrow(() -> createPhoto("name", "image/jpeg", 1024L, position));
    }

    @Test
    public void shouldCreateObjectWhenAllGood() {
        assertDoesNotThrow(() -> createPhoto("name", "image/jpeg", 1024L, (short) 1));
    }

    private Photo createPhoto(String name, String mimeType, Long sizeBytes, Short position) {
        return new Photo(UUID.randomUUID(), name, mimeType, sizeBytes, position);
    }
}
