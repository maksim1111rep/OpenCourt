package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class WeekScheduleTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullSchedule() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> new WeekSchedule(null));
        assertEquals("Schedule must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenScheduleDoesNotContainAllDays() {
        Map<DayOfWeek, DaySchedule> schedule = Map.of(DayOfWeek.MONDAY, new DayScheduleDayOff());
        assertThrows(IllegalArgumentException.class, () -> new WeekSchedule(schedule));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenScheduleContains6DaysAnd1Null() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(),
                DayOfWeek.SATURDAY, new DayScheduleDayOff()
        ));
        schedule.put(null, new DayScheduleDayOff());
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new WeekSchedule(schedule));
        assertEquals("Schedule does not contain SUNDAY", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenScheduleContainsNullValue() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(),
                DayOfWeek.SATURDAY, new DayScheduleDayOff()
        ));
        schedule.put(DayOfWeek.SUNDAY, null);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new WeekSchedule(schedule));
        assertEquals("Schedule of the SUNDAY must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenContainsNullKey() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(),
                DayOfWeek.SUNDAY, new DayScheduleDayOff()
        ));
        schedule.put(null, new DayScheduleDayOff());
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new WeekSchedule(schedule));
        assertEquals("Schedule must not contain null day", exception.getMessage());
    }

    @Test
    public void shouldCreateScheduleWhenAllGood() {
        Map<DayOfWeek, DaySchedule> schedule = Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(),
                DayOfWeek.SUNDAY, new DayScheduleDayOff()
        );
        WeekSchedule weekSchedule = assertDoesNotThrow(() -> new WeekSchedule(schedule));
        assertEquals(schedule, weekSchedule.schedule());
    }

    @Test
    public void shouldNotChangeScheduleWhenSourceMapIsModified() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(),
                DayOfWeek.SUNDAY, new DayScheduleDayOff()
        ));

        Map<DayOfWeek, DaySchedule> scheduleCopy = new HashMap<>(schedule);
        WeekSchedule weekSchedule = new WeekSchedule(schedule);

        schedule.clear();

        assertEquals(scheduleCopy, weekSchedule.schedule());
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedMapIsModified() {
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(),
                DayOfWeek.SUNDAY, new DayScheduleDayOff()
        ));

        WeekSchedule weekSchedule = new WeekSchedule(schedule);
        Map<DayOfWeek, DaySchedule> changedSchedule = weekSchedule.schedule();
        assertThrows(UnsupportedOperationException.class, () -> changedSchedule.clear());
    }
}
