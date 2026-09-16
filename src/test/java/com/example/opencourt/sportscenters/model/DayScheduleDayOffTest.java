package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DayScheduleDayOffTest {
    @Test
    public void shouldReturnDayOffType() {
        DaySchedule dayOff = new DayScheduleDayOff(null);

        assertEquals(DayType.DAY_OFF, dayOff.dayType());
    }

    @Test
    public void shouldReturnEmptyUnmodifiableRanges() {
        DaySchedule dayOff = new DayScheduleDayOff(null);

        assertTrue(dayOff.ranges().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> dayOff.ranges().clear());
    }
}
