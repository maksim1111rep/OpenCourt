package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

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

    @Test
    public void shouldReturnId() {
        UUID id = UUID.randomUUID();
        DaySchedule dayOff = new DayScheduleDayOff(id);

        assertEquals(id, dayOff.id());
    }
}
