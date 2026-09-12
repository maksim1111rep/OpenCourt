package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class DayScheduleMapperTest {
    @Mock
    private TimeRangeMapper timeRangeMapper;

    @InjectMocks
    private DayScheduleMapper dayScheduleMapper;

    private CreateDayScheduleRequest createDayScheduleRequest(
            DayOfWeek dayOfWeek, DayType dayType, List<CreateTimeRangeRequest> ranges) {
        return new CreateDayScheduleRequest(dayOfWeek, dayType, ranges);
    }

    private CreateTimeRangeRequest createTimeRangeRequest(LocalTime startTime, LocalTime endTime) {
        return new CreateTimeRangeRequest(startTime, endTime);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenDayOffContainsTimeRanges() {
        CreateTimeRangeRequest timeRangeRequest = createTimeRangeRequest(
                LocalTime.of(1, 10), LocalTime.of(3, 10));
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of(timeRangeRequest);
        CreateDayScheduleRequest dayScheduleRequest = createDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.DAY_OFF, timeRangeRequestList);

        IllegalArgumentException exception =  assertThrows(
                IllegalArgumentException.class, () -> dayScheduleMapper.toModel(dayScheduleRequest));
        assertEquals("Day off must not contain time ranges", exception.getMessage());
        verifyNoInteractions(timeRangeMapper);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenOpen24HoursDayContainsTimeRanges() {
        CreateTimeRangeRequest timeRangeRequest = createTimeRangeRequest(
                LocalTime.of(1, 10), LocalTime.of(3, 10));
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of(timeRangeRequest);
        CreateDayScheduleRequest dayScheduleRequest = createDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, timeRangeRequestList);

        IllegalArgumentException exception =  assertThrows(
                IllegalArgumentException.class, () -> dayScheduleMapper.toModel(dayScheduleRequest));
        assertEquals("Open 24 hours day must not contain time ranges", exception.getMessage());
        verifyNoInteractions(timeRangeMapper);
    }

    @Test
    public void shouldMapDayScheduleRequestWithDayOffTypeToModelWhenAllGood() {
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of();
        CreateDayScheduleRequest dayScheduleRequest = createDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.DAY_OFF, timeRangeRequestList);

        DayScheduleDayOff dayOff = (DayScheduleDayOff)
                assertDoesNotThrow(() -> dayScheduleMapper.toModel(dayScheduleRequest));
        verifyNoInteractions(timeRangeMapper);
        assertNull(dayOff.id());
    }

    @Test
    public void shouldMapDayScheduleRequestWithOpen24HoursTypeToModelWhenAllGood() {
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of();
        CreateDayScheduleRequest dayScheduleRequest = createDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, timeRangeRequestList);

        DayScheduleOpen24Hours open24Hours = (DayScheduleOpen24Hours)
                assertDoesNotThrow(() -> dayScheduleMapper.toModel(dayScheduleRequest));
        verifyNoInteractions(timeRangeMapper);
        assertNull(open24Hours.id());
    }

    @Test
    public void shouldMapDayScheduleRequestWithWorkDayTypeToModelWhenAllGood() {
        LocalTime startTime1 = LocalTime.of(1, 10), endTime1 = LocalTime.of(3, 10);
        CreateTimeRangeRequest timeRangeRequest1 = createTimeRangeRequest(startTime1, endTime1);
        LocalTime startTime2 = LocalTime.of(10, 10), endTime2 = LocalTime.of(20, 10);
        CreateTimeRangeRequest timeRangeRequest2 = createTimeRangeRequest(startTime2, endTime2);
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of(timeRangeRequest1, timeRangeRequest2);
        TimeRange timeRangeModel1 = new TimeRange(null, startTime1, endTime1);
        TimeRange timeRangeModel2 = new TimeRange(null, startTime2, endTime2);
        when(timeRangeMapper.toModel(timeRangeRequest1)).thenReturn(timeRangeModel1);
        when(timeRangeMapper.toModel(timeRangeRequest2)).thenReturn(timeRangeModel2);
        CreateDayScheduleRequest dayScheduleRequest = createDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.WORK_DAY, timeRangeRequestList);

        DayScheduleWorkDay workDay = (DayScheduleWorkDay)
                assertDoesNotThrow(() -> dayScheduleMapper.toModel(dayScheduleRequest));
        verify(timeRangeMapper).toModel(timeRangeRequest1);
        verify(timeRangeMapper).toModel(timeRangeRequest2);
        assertNull(workDay.id());
        assertEquals(List.of(timeRangeModel1, timeRangeModel2), workDay.ranges());
    }
}
