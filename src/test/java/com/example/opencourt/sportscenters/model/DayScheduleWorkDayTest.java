package com.example.opencourt.sportscenters.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

public class DayScheduleWorkDayTest {
    @Test
    public void shouldReturnWorkDayType() {
        DaySchedule workDay = new DayScheduleWorkDay(null, List.of(
                new TimeRange(null, LocalTime.of(10, 0), LocalTime.of(11, 0))));

        assertEquals(DayType.WORK_DAY, workDay.dayType());
    }

    @Test
    public void shouldReturnId() {
        UUID id = UUID.randomUUID();
        DaySchedule workDay = new DayScheduleWorkDay(id, List.of(
                new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60))));

        assertEquals(id, workDay.id());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullListRanges() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new DayScheduleWorkDay(UUID.randomUUID(), null));
        assertEquals("Time ranges should not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenEmptyListTimeRange() {
        List<TimeRange> ranges = new ArrayList<>();
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new DayScheduleWorkDay(UUID.randomUUID(), ranges));
        assertEquals("Time ranges should not be empty", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullTimeRangeInList() {
        List<TimeRange> ranges = new ArrayList<>();
        ranges.addLast(null);
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new DayScheduleWorkDay(UUID.randomUUID(), ranges));
        assertEquals("Time range in list should not be null", exception.getMessage());
    }

    @Test
    public void shouldNotChangeRangesWhenSourceListIsModified() {
        List<TimeRange> ranges = new ArrayList<>(List.of(
                new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)),
                new TimeRange(null, LocalTime.ofSecondOfDay(3 * 60), LocalTime.ofSecondOfDay(4 * 60))));
        List<TimeRange> rangesCopy = new ArrayList<>(ranges);
        DayScheduleWorkDay scheduleWorkDay = new DayScheduleWorkDay(UUID.randomUUID(), ranges);
        ranges.clear();
        assertEquals(rangesCopy, scheduleWorkDay.ranges());
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedListIsModified() {
        List<TimeRange> ranges = List.of(
                new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)),
                new TimeRange(null, LocalTime.ofSecondOfDay(3 * 60), LocalTime.ofSecondOfDay(4 * 60)));
        DayScheduleWorkDay scheduleWorkDay = new DayScheduleWorkDay(UUID.randomUUID(), ranges);
        assertThrows(UnsupportedOperationException.class, () -> scheduleWorkDay.ranges().clear());
    }

    @ParameterizedTest
    @MethodSource("provideValidTimeRangeListRoles")
    public void shouldCreateObjectWhenValidRanges(List<TimeRange> ranges) {
        DayScheduleWorkDay workDay = assertDoesNotThrow(
                () -> new DayScheduleWorkDay(UUID.randomUUID(), ranges));
        assertEquals(ranges, workDay.ranges());
    }

    private static Stream<Arguments> provideValidTimeRangeListRoles() {
        return Stream.of(
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(3 * 60), LocalTime.ofSecondOfDay(4 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(1438 * 60), LocalTime.ofSecondOfDay(1439 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(900 * 60), LocalTime.ofSecondOfDay(1000 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(1100 * 60), LocalTime.ofSecondOfDay(1439 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(3 * 60), LocalTime.ofSecondOfDay(4 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(200 * 60), LocalTime.ofSecondOfDay(365 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(123 * 60), LocalTime.ofSecondOfDay(144 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(800 * 60), LocalTime.ofSecondOfDay(966 * 60))))
        );
    }

    @ParameterizedTest
    @MethodSource("provideInvalidTimeRangeListsRoles")
    public void shouldThrowIllegalArgumentExceptionWhenInvalidRanges(List<TimeRange> ranges) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> new DayScheduleWorkDay(UUID.randomUUID(), ranges));
        assertEquals("Time ranges should not overlap", exception.getMessage());
    }

    private static Stream<Arguments> provideInvalidTimeRangeListsRoles() {
        return Stream.of(
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(2 * 60), LocalTime.ofSecondOfDay(4 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(900 * 60), LocalTime.ofSecondOfDay(1438 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(1438 * 60), LocalTime.ofSecondOfDay(1439 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(900 * 60), LocalTime.ofSecondOfDay(1000 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(950 * 60), LocalTime.ofSecondOfDay(1150 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(2 * 60), LocalTime.ofSecondOfDay(4 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(1 * 60), LocalTime.ofSecondOfDay(2 * 60)))),
                Arguments.of(List.of(
                        new TimeRange(null, LocalTime.ofSecondOfDay(200 * 60), LocalTime.ofSecondOfDay(365 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(123 * 60), LocalTime.ofSecondOfDay(144 * 60)),
                        new TimeRange(null, LocalTime.ofSecondOfDay(360 * 60), LocalTime.ofSecondOfDay(966 * 60))))
        );
    }
}
