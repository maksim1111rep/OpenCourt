package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class TimeRangeTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullStartTime() {
        LocalTime endTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(UUID.randomUUID(), null, endTime));
        assertEquals("Start time must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullEndTime() {
        LocalTime startTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(UUID.randomUUID(), startTime, null));
        assertEquals("End time must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenStartTimeEqualsEndTime() {
        LocalTime startTime = LocalTime.of(1, 1);
        LocalTime endTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(UUID.randomUUID(), startTime, endTime));
        assertEquals("Start time must be before end time", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenStartTimeAfterEndTime() {
        LocalTime startTime = LocalTime.of(10, 10);
        LocalTime endTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(UUID.randomUUID(), startTime, endTime));
        assertEquals("Start time must be before end time", exception.getMessage());
    }

    @Test
    public void shouldCreateObjectWhenAllGood() {
        LocalTime startTime = LocalTime.of(1, 1);
        LocalTime endTime = LocalTime.of(10, 10);
        assertDoesNotThrow(() -> new TimeRange(UUID.randomUUID(), startTime, endTime));
    }
}

