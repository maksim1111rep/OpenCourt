package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.model.DayType;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class UniqueDayOfWeekValidatorTest {
    private final UniqueDayOfWeekValidator uniqueDayOfWeekValidator = new UniqueDayOfWeekValidator();

    private CreateDayScheduleRequest create(DayOfWeek dayOfWeek) {
        return new CreateDayScheduleRequest(dayOfWeek, DayType.DAY_OFF, List.of());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenRepeatingDaysOfWeek() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                create(DayOfWeek.MONDAY), create(DayOfWeek.TUESDAY), create(DayOfWeek.WEDNESDAY),
                create(DayOfWeek.THURSDAY), create(DayOfWeek.FRIDAY), create(DayOfWeek.FRIDAY),
                create(DayOfWeek.SATURDAY));
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> uniqueDayOfWeekValidator.validate(dayScheduleRequests));
        assertEquals("Days of week in request must be unique", exception.getMessage());
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenListIsEmpty() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of();
        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(dayScheduleRequests));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenListHasLessThan7Days() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                create(DayOfWeek.MONDAY), create(DayOfWeek.TUESDAY), create(DayOfWeek.WEDNESDAY));
        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(dayScheduleRequests));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenAll7Days() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                create(DayOfWeek.MONDAY), create(DayOfWeek.TUESDAY), create(DayOfWeek.WEDNESDAY),
                create(DayOfWeek.THURSDAY), create(DayOfWeek.FRIDAY),
                create(DayOfWeek.SATURDAY), create(DayOfWeek.SUNDAY));
        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(dayScheduleRequests));
    }
}
