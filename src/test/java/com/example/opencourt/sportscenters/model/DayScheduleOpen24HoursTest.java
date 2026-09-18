package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class DayScheduleOpen24HoursTest {
    @Test
    public void shouldReturnOpen24HoursType() {
        DaySchedule open24Hours = new DayScheduleOpen24Hours(null);

        assertEquals(DayType.OPEN_24_HOURS, open24Hours.dayType());
    }

    @Test
    public void shouldReturnEmptyUnmodifiableRanges() {
        DaySchedule open24Hours = new DayScheduleOpen24Hours(null);

        assertTrue(open24Hours.ranges().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> open24Hours.ranges().clear());
    }

    @Test
    public void shouldReturnId() {
        UUID id = UUID.randomUUID();
        DaySchedule open24Hours = new DayScheduleOpen24Hours(id);

        assertEquals(id, open24Hours.id());
    }
}
