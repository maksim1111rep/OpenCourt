package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.model.DayType;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.List;

import static com.example.opencourt.cities.CityFixtures.moscowId;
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
        CreateSportsCenterRequest request = createSportsCenterRequest(dayScheduleRequests);
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> uniqueDayOfWeekValidator.validate(request));
        assertEquals("Days of week in request must be unique", exception.getMessage());
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenListIsEmpty() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of();
        CreateSportsCenterRequest request = createSportsCenterRequest(dayScheduleRequests);
        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenListHasLessThan7Days() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                create(DayOfWeek.MONDAY), create(DayOfWeek.TUESDAY), create(DayOfWeek.WEDNESDAY));
        CreateSportsCenterRequest request = createSportsCenterRequest(dayScheduleRequests);
        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenAll7Days() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                create(DayOfWeek.MONDAY), create(DayOfWeek.TUESDAY), create(DayOfWeek.WEDNESDAY),
                create(DayOfWeek.THURSDAY), create(DayOfWeek.FRIDAY),
                create(DayOfWeek.SATURDAY), create(DayOfWeek.SUNDAY));
        CreateSportsCenterRequest request = createSportsCenterRequest(dayScheduleRequests);
        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenPatchRequestContainsRepeatingDaysOfWeek() {
        List<UpdateDayScheduleRequest> dayScheduleRequests = List.of(
                update(DayOfWeek.MONDAY), update(DayOfWeek.FRIDAY), update(DayOfWeek.FRIDAY));
        PatchSportsCenterRequest request = createPatchSportsCenterRequest(dayScheduleRequests);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> uniqueDayOfWeekValidator.validate(request));

        assertEquals("Days of week in request must be unique", exception.getMessage());
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenPatchRequestContainsUniqueDays() {
        List<UpdateDayScheduleRequest> dayScheduleRequests = List.of(
                update(DayOfWeek.MONDAY), update(DayOfWeek.FRIDAY));
        PatchSportsCenterRequest request = createPatchSportsCenterRequest(dayScheduleRequests);

        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenPatchRequestDoesNotContainWeekSchedule() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();

        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenPatchRequestScheduleIsEmpty() {
        PatchSportsCenterRequest request = createPatchSportsCenterRequest(List.of());

        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    @Test
    public void shouldDoesNotThrowExceptionWhenPatchRequestContainsAll7Days() {
        List<UpdateDayScheduleRequest> dayScheduleRequests = List.of(
                update(DayOfWeek.MONDAY), update(DayOfWeek.TUESDAY), update(DayOfWeek.WEDNESDAY),
                update(DayOfWeek.THURSDAY), update(DayOfWeek.FRIDAY),
                update(DayOfWeek.SATURDAY), update(DayOfWeek.SUNDAY));
        PatchSportsCenterRequest request = createPatchSportsCenterRequest(dayScheduleRequests);

        assertDoesNotThrow(() -> uniqueDayOfWeekValidator.validate(request));
    }

    private UpdateDayScheduleRequest update(DayOfWeek dayOfWeek) {
        return new UpdateDayScheduleRequest(dayOfWeek, DayType.DAY_OFF, List.of());
    }

    private CreateSportsCenterRequest createSportsCenterRequest(List<CreateDayScheduleRequest> weekSchedule) {
        return new CreateSportsCenterRequest("Center", moscowId(), "Lenina 1", weekSchedule, "+79001234567", List.of());
    }

    private PatchSportsCenterRequest createPatchSportsCenterRequest(List<UpdateDayScheduleRequest> weekSchedule) {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(weekSchedule);
        return request;
    }
}
