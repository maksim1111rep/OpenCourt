package com.example.opencourt.sportscenters.mapper.strategy;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.mapper.TimeRangeMapper;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class WorkDayScheduleMappingStrategyTest {

    @Mock
    private TimeRangeMapper timeRangeMapper;

    @InjectMocks
    private WorkDayScheduleMappingStrategy strategy;

    @Test
    public void shouldSupportWorkDayType() {
        DayType result = assertDoesNotThrow(strategy::supportedType);

        assertEquals(DayType.WORK_DAY, result);
    }

    @Test
    public void shouldMapCreateRequestToModel() {
        LocalTime startTime1 = LocalTime.of(1, 10), endTime1 = LocalTime.of(3, 10);
        CreateTimeRangeRequest timeRangeRequest1 = new CreateTimeRangeRequest(startTime1, endTime1);
        LocalTime startTime2 = LocalTime.of(10, 10), endTime2 = LocalTime.of(20, 10);
        CreateTimeRangeRequest timeRangeRequest2 = new CreateTimeRangeRequest(startTime2, endTime2);
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of(timeRangeRequest1, timeRangeRequest2);
        TimeRange timeRangeModel1 = new TimeRange(null, startTime1, endTime1);
        TimeRange timeRangeModel2 = new TimeRange(null, startTime2, endTime2);
        when(timeRangeMapper.toModel(same(timeRangeRequest1))).thenReturn(timeRangeModel1);
        when(timeRangeMapper.toModel(same(timeRangeRequest2))).thenReturn(timeRangeModel2);
        CreateDayScheduleRequest dayScheduleRequest =
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.WORK_DAY, timeRangeRequestList);
        DaySchedule expectedDaySchedule = new DayScheduleWorkDay(null, List.of(timeRangeModel1, timeRangeModel2));

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleRequest));

        assertEquals(expectedDaySchedule, actualDaySchedule);
        verify(timeRangeMapper).toModel(same(timeRangeRequest1));
        verify(timeRangeMapper).toModel(same(timeRangeRequest2));
        verifyNoMoreInteractions(timeRangeMapper);
    }

    @Test
    public void shouldMapUpdateRequestToModel() {
        LocalTime startTime1 = LocalTime.of(9, 0), endTime1 = LocalTime.of(10, 0);
        LocalTime startTime2 = LocalTime.of(11, 0), endTime2 = LocalTime.of(12, 0);
        UpdateTimeRangeRequest timeRangeRequest1 = new UpdateTimeRangeRequest(startTime1, endTime1);
        UpdateTimeRangeRequest timeRangeRequest2 = new UpdateTimeRangeRequest(startTime2, endTime2);
        TimeRange timeRangeModel1 = new TimeRange(null, startTime1, endTime1);
        TimeRange timeRangeModel2 = new TimeRange(null, startTime2, endTime2);
        when(timeRangeMapper.toModel(same(timeRangeRequest1))).thenReturn(timeRangeModel1);
        when(timeRangeMapper.toModel(same(timeRangeRequest2))).thenReturn(timeRangeModel2);
        UpdateDayScheduleRequest dayScheduleRequest = new UpdateDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.WORK_DAY, List.of(timeRangeRequest1, timeRangeRequest2));
        DaySchedule expectedDaySchedule =
                new DayScheduleWorkDay(null, List.of(timeRangeModel1, timeRangeModel2));

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleRequest));

        assertEquals(expectedDaySchedule, actualDaySchedule);
        verify(timeRangeMapper).toModel(same(timeRangeRequest1));
        verify(timeRangeMapper).toModel(same(timeRangeRequest2));
        verifyNoMoreInteractions(timeRangeMapper);
    }

    @Test
    public void shouldMapEntityToModelWithRangesAndId() {
        UUID dayScheduleId = UUID.randomUUID();
        DayScheduleEntity dayScheduleEntity =
                new DayScheduleEntity(new SportsCenterEntity(), DayOfWeek.FRIDAY, DayType.WORK_DAY);
        ReflectionTestUtils.setField(dayScheduleEntity, "id", dayScheduleId);
        TimeRangeEntity timeRangeEntity1 = new TimeRangeEntity();
        TimeRangeEntity timeRangeEntity2 = new TimeRangeEntity();
        dayScheduleEntity.addTimeRange(timeRangeEntity1);
        dayScheduleEntity.addTimeRange(timeRangeEntity2);
        TimeRange timeRangeModel1 = new TimeRange(UUID.randomUUID(), LocalTime.of(9, 0), LocalTime.of(10, 0));
        TimeRange timeRangeModel2 = new TimeRange(UUID.randomUUID(), LocalTime.of(11, 0), LocalTime.of(12, 0));
        when(timeRangeMapper.toModel(same(timeRangeEntity1))).thenReturn(timeRangeModel1);
        when(timeRangeMapper.toModel(same(timeRangeEntity2))).thenReturn(timeRangeModel2);
        DaySchedule expectedDaySchedule =
                new DayScheduleWorkDay(dayScheduleId, List.of(timeRangeModel1, timeRangeModel2));

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleEntity));

        assertEquals(expectedDaySchedule, actualDaySchedule);
        verify(timeRangeMapper).toModel(same(timeRangeEntity1));
        verify(timeRangeMapper).toModel(same(timeRangeEntity2));
        verifyNoMoreInteractions(timeRangeMapper);
    }

    @Test
    public void shouldPropagateExceptionAndStopMappingWhenTimeRangeMappingFails() {
        CreateTimeRangeRequest failingRequest = new CreateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(3, 10));
        CreateTimeRangeRequest unprocessedRequest =
                new CreateTimeRangeRequest(LocalTime.of(10, 10), LocalTime.of(20, 10));
        CreateDayScheduleRequest request = new CreateDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.WORK_DAY, List.of(failingRequest, unprocessedRequest));
        RuntimeException expectedException = new RuntimeException("Time range mapping failed");
        when(timeRangeMapper.toModel(same(failingRequest))).thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class, () -> strategy.toModel(request));

        assertSame(expectedException, exception);
        verify(timeRangeMapper).toModel(same(failingRequest));
        verify(timeRangeMapper, never()).toModel(same(unprocessedRequest));
        verifyNoMoreInteractions(timeRangeMapper);
    }

    @Test
    public void shouldPropagateExceptionAndStopUpdateMappingWhenTimeRangeMappingFails() {
        UpdateTimeRangeRequest failingRequest =
                new UpdateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(3, 10));
        UpdateTimeRangeRequest unprocessedRequest =
                new UpdateTimeRangeRequest(LocalTime.of(10, 10), LocalTime.of(20, 10));
        UpdateDayScheduleRequest request = new UpdateDayScheduleRequest(
                DayOfWeek.MONDAY, DayType.WORK_DAY, List.of(failingRequest, unprocessedRequest));
        RuntimeException expectedException = new RuntimeException("Time range mapping failed");
        when(timeRangeMapper.toModel(same(failingRequest))).thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class, () -> strategy.toModel(request));

        assertSame(expectedException, exception);
        verify(timeRangeMapper).toModel(same(failingRequest));
        verify(timeRangeMapper, never()).toModel(same(unprocessedRequest));
        verifyNoMoreInteractions(timeRangeMapper);
    }
}
