package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

public class TimeRangeTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullStartTime() {
        LocalTime endTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(null, endTime));
        assertEquals("Start time must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullEndTime() {
        LocalTime startTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(startTime, null));
        assertEquals("End time must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenStartTimeEqualsEndTime() {
        LocalTime startTime = LocalTime.of(1, 1);
        LocalTime endTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(startTime, endTime));
        assertEquals("Start time must be before end time", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenStartTimeAfterEndTime() {
        LocalTime startTime = LocalTime.of(10, 10);
        LocalTime endTime = LocalTime.of(1, 1);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new TimeRange(startTime, endTime));
        assertEquals("Start time must be before end time", exception.getMessage());
    }

    @Test
    public void shouldCreateObjectWhenAllGood() {
        LocalTime startTime = LocalTime.of(1, 1);
        LocalTime endTime = LocalTime.of(10, 10);
        assertDoesNotThrow(() -> new TimeRange(startTime, endTime));
    }

    @Test
    public void shouldReturnZeroWhenTimeRangesAreEqual() {
        TimeRange timeRange1 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(10, 10));
        TimeRange timeRange2 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(10, 10));
        assertEquals(0, timeRange1.compareTo(timeRange2));
    }

    @Test
    public void shouldReturnNegativeValueWhenStartTimesAreEqualAndFirstEndTimeIsEarlier() {
        TimeRange timeRange1 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(2, 2));
        TimeRange timeRange2 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(10, 10));
        assertTrue(timeRange1.compareTo(timeRange2) < 0);
    }

    @Test
    public void shouldReturnPositiveValueWhenStartTimesAreEqualAndFirstEndTimeIsLater() {
        TimeRange timeRange1 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(10, 10));
        TimeRange timeRange2 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(2, 2));
        assertTrue(timeRange1.compareTo(timeRange2) > 0);
    }

    @Test
    public void shouldReturnNegativeValueWhenFirstStartTimeIsEarlier() {
        TimeRange timeRange1 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(10, 10));
        TimeRange timeRange2 = new TimeRange(LocalTime.of(10, 10), LocalTime.of(20, 20));
        assertTrue(timeRange1.compareTo(timeRange2) < 0);
    }

    @Test
    public void shouldReturnPositiveValueWhenFirstStartTimeIsLater() {
        TimeRange timeRange1 = new TimeRange(LocalTime.of(10, 10), LocalTime.of(20, 20));
        TimeRange timeRange2 = new TimeRange(LocalTime.of(1, 1), LocalTime.of(10, 10));
        assertTrue(timeRange1.compareTo(timeRange2) > 0);
    }
}

