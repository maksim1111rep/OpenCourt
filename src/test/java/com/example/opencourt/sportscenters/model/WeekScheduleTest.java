package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class WeekScheduleTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullSchedule() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> new WeekSchedule(null));
        assertEquals("Schedule must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenScheduleDoesNotContainAllDays() {
        Map<DayOfWeek, DaySchedule> schedule = Map.of(DayOfWeek.MONDAY, dayOff());
        assertThrows(IllegalArgumentException.class, () -> new WeekSchedule(schedule));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenScheduleContains6DaysAnd1Null() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, dayOff(),
                DayOfWeek.TUESDAY, dayOff(),
                DayOfWeek.WEDNESDAY, dayOff(),
                DayOfWeek.THURSDAY, dayOff(),
                DayOfWeek.FRIDAY, dayOff(),
                DayOfWeek.SATURDAY, dayOff()
        ));
        schedule.put(null, dayOff());
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new WeekSchedule(schedule));
        assertEquals("Schedule does not contain SUNDAY", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenScheduleContainsNullValue() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, dayOff(),
                DayOfWeek.TUESDAY, dayOff(),
                DayOfWeek.WEDNESDAY, dayOff(),
                DayOfWeek.THURSDAY, dayOff(),
                DayOfWeek.FRIDAY, dayOff(),
                DayOfWeek.SATURDAY, dayOff()
        ));
        schedule.put(DayOfWeek.SUNDAY, null);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new WeekSchedule(schedule));
        assertEquals("Schedule of the SUNDAY must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenContainsNullKey() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, dayOff(),
                DayOfWeek.TUESDAY, dayOff(),
                DayOfWeek.WEDNESDAY, dayOff(),
                DayOfWeek.THURSDAY, dayOff(),
                DayOfWeek.FRIDAY, dayOff(),
                DayOfWeek.SATURDAY, dayOff(),
                DayOfWeek.SUNDAY, dayOff()
        ));
        schedule.put(null, dayOff());
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new WeekSchedule(schedule));
        assertEquals("Schedule must not contain null day", exception.getMessage());
    }

    @Test
    public void shouldCreateScheduleWhenAllGood() {
        Map<DayOfWeek, DaySchedule> schedule = Map.of(
                DayOfWeek.MONDAY, dayOff(),
                DayOfWeek.TUESDAY, dayOff(),
                DayOfWeek.WEDNESDAY, dayOff(),
                DayOfWeek.THURSDAY, dayOff(),
                DayOfWeek.FRIDAY, dayOff(),
                DayOfWeek.SATURDAY, dayOff(),
                DayOfWeek.SUNDAY, dayOff()
        );
        WeekSchedule weekSchedule = assertDoesNotThrow(() -> new WeekSchedule(schedule));
        assertEquals(schedule, weekSchedule.schedule());
    }

    @Test
    public void shouldNotChangeScheduleWhenSourceMapIsModified() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, dayOff(),
                DayOfWeek.TUESDAY, dayOff(),
                DayOfWeek.WEDNESDAY, dayOff(),
                DayOfWeek.THURSDAY, dayOff(),
                DayOfWeek.FRIDAY, dayOff(),
                DayOfWeek.SATURDAY, dayOff(),
                DayOfWeek.SUNDAY, dayOff()
        ));

        Map<DayOfWeek, DaySchedule> scheduleCopy = new HashMap<>(schedule);
        WeekSchedule weekSchedule = new WeekSchedule(schedule);

        schedule.clear();

        assertEquals(scheduleCopy, weekSchedule.schedule());
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedMapIsModified() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, dayOff(),
                DayOfWeek.TUESDAY, dayOff(),
                DayOfWeek.WEDNESDAY, dayOff(),
                DayOfWeek.THURSDAY, dayOff(),
                DayOfWeek.FRIDAY, dayOff(),
                DayOfWeek.SATURDAY, dayOff(),
                DayOfWeek.SUNDAY, dayOff()
        ));

        WeekSchedule weekSchedule = new WeekSchedule(schedule);
        Map<DayOfWeek, DaySchedule> changedSchedule = weekSchedule.schedule();
        assertThrows(UnsupportedOperationException.class, () -> changedSchedule.clear());
    }

    private DayScheduleDayOff dayOff() {
        return new DayScheduleDayOff(UUID.randomUUID());
    }
}
