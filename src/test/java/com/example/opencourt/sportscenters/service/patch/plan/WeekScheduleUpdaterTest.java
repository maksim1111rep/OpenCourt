package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.mapper.DayScheduleMapper;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class WeekScheduleUpdaterTest {

    @Mock
    private DayScheduleMapper dayScheduleMapper;

    @InjectMocks
    private WeekScheduleUpdater weekScheduleUpdater;

    @Test
    public void shouldKeepCurrentScheduleWhenUpdateRequestsAreEmpty() {
        WeekSchedule currentSchedule = weekSchedule();

        WeekSchedule updatedSchedule =
                assertDoesNotThrow(() -> weekScheduleUpdater.update(currentSchedule, List.of()));

        assertEquals(currentSchedule, updatedSchedule);
        verifyNoInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldReplaceSpecifiedDayAndKeepOtherDays() {
        WeekSchedule currentSchedule = weekSchedule();
        UpdateDayScheduleRequest request =
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, List.of());
        DaySchedule updatedMonday = new DayScheduleOpen24Hours(null);
        when(dayScheduleMapper.toModel(same(request))).thenReturn(updatedMonday);
        Map<DayOfWeek, DaySchedule> expectedDays = new HashMap<>(currentSchedule.schedule());
        expectedDays.put(DayOfWeek.MONDAY, updatedMonday);
        WeekSchedule expectedSchedule = new WeekSchedule(expectedDays);

        WeekSchedule updatedSchedule =
                assertDoesNotThrow(() -> weekScheduleUpdater.update(currentSchedule, List.of(request)));

        assertEquals(expectedSchedule, updatedSchedule);
        verify(dayScheduleMapper).toModel(same(request));
        verifyNoMoreInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldReplaceAllDays() {
        WeekSchedule currentSchedule = weekSchedule();
        LocalTime wednesdayStartTime = LocalTime.of(9, 0), wednesdayEndTime = LocalTime.of(10, 0);
        LocalTime thursdayStartTime = LocalTime.of(10, 0), thursdayEndTime = LocalTime.of(11, 0);
        LocalTime fridayStartTime = LocalTime.of(11, 0), fridayEndTime = LocalTime.of(12, 0);
        LocalTime saturdayStartTime = LocalTime.of(12, 0), saturdayEndTime = LocalTime.of(13, 0);
        LocalTime sundayStartTime = LocalTime.of(13, 0), sundayEndTime = LocalTime.of(14, 0);
        UpdateDayScheduleRequest mondayRequest = dayOffRequest(DayOfWeek.MONDAY);
        UpdateDayScheduleRequest tuesdayRequest = open24HoursRequest(DayOfWeek.TUESDAY);
        UpdateDayScheduleRequest wednesdayRequest =
                workDayRequest(DayOfWeek.WEDNESDAY, wednesdayStartTime, wednesdayEndTime);
        UpdateDayScheduleRequest thursdayRequest =
                workDayRequest(DayOfWeek.THURSDAY, thursdayStartTime, thursdayEndTime);
        UpdateDayScheduleRequest fridayRequest =
                workDayRequest(DayOfWeek.FRIDAY, fridayStartTime, fridayEndTime);
        UpdateDayScheduleRequest saturdayRequest =
                workDayRequest(DayOfWeek.SATURDAY, saturdayStartTime, saturdayEndTime);
        UpdateDayScheduleRequest sundayRequest =
                workDayRequest(DayOfWeek.SUNDAY, sundayStartTime, sundayEndTime);
        List<UpdateDayScheduleRequest> requests = List.of(mondayRequest, tuesdayRequest, wednesdayRequest,
                thursdayRequest, fridayRequest, saturdayRequest, sundayRequest);

        Map<DayOfWeek, DaySchedule> expectedDays = Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(null),
                DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(null),
                DayOfWeek.WEDNESDAY, workDay(wednesdayStartTime, wednesdayEndTime),
                DayOfWeek.THURSDAY, workDay(thursdayStartTime, thursdayEndTime),
                DayOfWeek.FRIDAY, workDay(fridayStartTime, fridayEndTime),
                DayOfWeek.SATURDAY, workDay(saturdayStartTime, saturdayEndTime),
                DayOfWeek.SUNDAY, workDay(sundayStartTime, sundayEndTime));
        for (UpdateDayScheduleRequest request : requests) {
            when(dayScheduleMapper.toModel(same(request))).thenReturn(expectedDays.get(request.dayOfWeek()));
        }
        WeekSchedule expectedSchedule = new WeekSchedule(expectedDays);

        WeekSchedule updatedSchedule =
                assertDoesNotThrow(() -> weekScheduleUpdater.update(currentSchedule, requests));

        assertEquals(expectedSchedule, updatedSchedule);
        for (UpdateDayScheduleRequest request : requests) {
            verify(dayScheduleMapper).toModel(same(request));
        }
        verifyNoMoreInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldPropagateExceptionAndStopUpdatingWhenDayScheduleMappingFails() {
        WeekSchedule currentSchedule = weekSchedule();
        WeekSchedule expectedCurrentSchedule = new WeekSchedule(currentSchedule.schedule());
        UpdateDayScheduleRequest successfulRequest = dayOffRequest(DayOfWeek.MONDAY);
        UpdateDayScheduleRequest failingRequest = dayOffRequest(DayOfWeek.TUESDAY);
        UpdateDayScheduleRequest unprocessedRequest = dayOffRequest(DayOfWeek.WEDNESDAY);
        DaySchedule updatedMonday = new DayScheduleDayOff(null);
        RuntimeException expectedException = new RuntimeException("Day schedule mapping failed");
        when(dayScheduleMapper.toModel(same(successfulRequest))).thenReturn(updatedMonday);
        when(dayScheduleMapper.toModel(same(failingRequest))).thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class, () -> weekScheduleUpdater.update(
                currentSchedule, List.of(successfulRequest, failingRequest, unprocessedRequest)));

        assertSame(expectedException, exception);
        assertEquals(expectedCurrentSchedule, currentSchedule);
        verify(dayScheduleMapper).toModel(same(successfulRequest));
        verify(dayScheduleMapper).toModel(same(failingRequest));
        verify(dayScheduleMapper, never()).toModel(same(unprocessedRequest));
        verifyNoMoreInteractions(dayScheduleMapper);
    }

    private static UpdateDayScheduleRequest dayOffRequest(DayOfWeek dayOfWeek) {
        return new UpdateDayScheduleRequest(dayOfWeek, DayType.DAY_OFF, List.of());
    }

    private static UpdateDayScheduleRequest open24HoursRequest(DayOfWeek dayOfWeek) {
        return new UpdateDayScheduleRequest(dayOfWeek, DayType.OPEN_24_HOURS, List.of());
    }

    private static UpdateDayScheduleRequest workDayRequest(
            DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {
        UpdateTimeRangeRequest timeRangeRequest = new UpdateTimeRangeRequest(startTime, endTime);
        return new UpdateDayScheduleRequest(dayOfWeek, DayType.WORK_DAY, List.of(timeRangeRequest));
    }

    private static DaySchedule workDay(LocalTime startTime, LocalTime endTime) {
        return new DayScheduleWorkDay(null, List.of(new TimeRange(null, startTime, endTime)));
    }

    private static WeekSchedule weekSchedule() {
        return new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(UUID.randomUUID())));
    }
}
