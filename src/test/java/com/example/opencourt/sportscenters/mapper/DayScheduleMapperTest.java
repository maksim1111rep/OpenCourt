package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.*;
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

    @Test
    public void shouldMapDayOffToEntityWithoutRanges() {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        DayScheduleDayOff dayOffModel = new DayScheduleDayOff(null);
        DayOfWeek dayOfWeek = DayOfWeek.MONDAY;
        DayType dayType = DayType.DAY_OFF;

        DayScheduleEntity dayScheduleEntity = dayScheduleMapper.toEntity(
                dayOfWeek, dayOffModel, sportsCenterEntity);

        verifyNoInteractions(timeRangeMapper);
        assertNull(dayScheduleEntity.getId());
        assertSame(sportsCenterEntity, dayScheduleEntity.getSportsCenter());
        assertEquals(dayOfWeek, dayScheduleEntity.getDayOfWeek());
        assertEquals(dayType, dayScheduleEntity.getDayType());
        assertTrue(dayScheduleEntity.getTimeRanges().isEmpty());
    }

    @Test
    public void shouldMapOpen24HoursToEntityWithoutRanges() {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        DayScheduleOpen24Hours open24HoursModel = new DayScheduleOpen24Hours(null);
        DayOfWeek dayOfWeek = DayOfWeek.TUESDAY;
        DayType dayType = DayType.OPEN_24_HOURS;

        DayScheduleEntity dayScheduleEntity = dayScheduleMapper.toEntity(
                dayOfWeek, open24HoursModel, sportsCenterEntity);

        verifyNoInteractions(timeRangeMapper);
        assertNull(dayScheduleEntity.getId());
        assertSame(sportsCenterEntity, dayScheduleEntity.getSportsCenter());
        assertEquals(dayOfWeek, dayScheduleEntity.getDayOfWeek());
        assertEquals(dayType, dayScheduleEntity.getDayType());
        assertTrue(dayScheduleEntity.getTimeRanges().isEmpty());
    }

    @Test
    public void shouldMapWorkDayToEntityWithRanges() {
        LocalTime startTime1 = LocalTime.of(9, 0), endTime1 = LocalTime.of(10, 0);
        LocalTime startTime2 = LocalTime.of(11, 0), endTime2 = LocalTime.of(12, 0);
        TimeRange timeRangeModel1 = new TimeRange(null, startTime1, endTime1);
        TimeRange timeRangeModel2 = new TimeRange(null, startTime2, endTime2);
        TimeRangeEntity timeRangeEntity1 = new TimeRangeEntity();
        TimeRangeEntity timeRangeEntity2 = new TimeRangeEntity();
        List<TimeRangeEntity> timeRangeEntityList = List.of(timeRangeEntity1, timeRangeEntity2);
        DayScheduleWorkDay workDayModel = new DayScheduleWorkDay(
                null, List.of(timeRangeModel1, timeRangeModel2));
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        DayOfWeek dayOfWeek = DayOfWeek.FRIDAY;
        DayType dayType = DayType.WORK_DAY;

        when(timeRangeMapper.toEntity(same(timeRangeModel1), any(DayScheduleEntity.class))).thenReturn(timeRangeEntity1);
        when(timeRangeMapper.toEntity(same(timeRangeModel2), any(DayScheduleEntity.class))).thenReturn(timeRangeEntity2);

        DayScheduleEntity dayScheduleEntity = dayScheduleMapper.toEntity(dayOfWeek, workDayModel, sportsCenterEntity);

        verify(timeRangeMapper).toEntity(same(timeRangeModel1), same(dayScheduleEntity));
        verify(timeRangeMapper).toEntity(same(timeRangeModel2), same(dayScheduleEntity));
        verifyNoMoreInteractions(timeRangeMapper);

        assertNull(dayScheduleEntity.getId());
        assertSame(sportsCenterEntity, dayScheduleEntity.getSportsCenter());
        assertEquals(dayOfWeek, dayScheduleEntity.getDayOfWeek());
        assertEquals(dayType, dayScheduleEntity.getDayType());
        assertEquals(timeRangeEntityList, dayScheduleEntity.getTimeRanges());
    }

    @Test
    public void shouldMapDayOffEntityToModelWithId() {
        UUID dayScheduleId = UUID.randomUUID();
        DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(
                new SportsCenterEntity(), DayOfWeek.MONDAY, DayType.DAY_OFF);
        ReflectionTestUtils.setField(dayScheduleEntity, "id", dayScheduleId);
        DayScheduleDayOff expectedDayOff = new DayScheduleDayOff(dayScheduleId);

        DaySchedule actualDaySchedule = dayScheduleMapper.toModel(dayScheduleEntity);

        verifyNoInteractions(timeRangeMapper);
        assertEquals(expectedDayOff, actualDaySchedule);
    }

    @Test
    public void shouldMapOpen24HoursEntityToModelWithId() {
        UUID dayScheduleId = UUID.randomUUID();
        DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(
                new SportsCenterEntity(), DayOfWeek.TUESDAY, DayType.OPEN_24_HOURS);
        ReflectionTestUtils.setField(dayScheduleEntity, "id", dayScheduleId);
        DayScheduleOpen24Hours expectedOpen24Hours = new DayScheduleOpen24Hours(dayScheduleId);

        DaySchedule actualDaySchedule = dayScheduleMapper.toModel(dayScheduleEntity);

        verifyNoInteractions(timeRangeMapper);
        assertEquals(expectedOpen24Hours, actualDaySchedule);
    }

    @Test
    public void shouldMapWorkDayEntityToModelWithRangesAndId() {
        UUID dayScheduleId = UUID.randomUUID();
        DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(
                new SportsCenterEntity(), DayOfWeek.FRIDAY, DayType.WORK_DAY);
        ReflectionTestUtils.setField(dayScheduleEntity, "id", dayScheduleId);
        TimeRangeEntity timeRangeEntity1 = new TimeRangeEntity();
        TimeRangeEntity timeRangeEntity2 = new TimeRangeEntity();
        dayScheduleEntity.addTimeRange(timeRangeEntity1);
        dayScheduleEntity.addTimeRange(timeRangeEntity2);
        TimeRange timeRangeModel1 = new TimeRange(
                UUID.randomUUID(), LocalTime.of(9, 0), LocalTime.of(10, 0));
        TimeRange timeRangeModel2 = new TimeRange(
                UUID.randomUUID(), LocalTime.of(11, 0), LocalTime.of(12, 0));
        DayScheduleWorkDay expectedWorkDay = new DayScheduleWorkDay(
                dayScheduleId, List.of(timeRangeModel1, timeRangeModel2));
        when(timeRangeMapper.toModel(timeRangeEntity1)).thenReturn(timeRangeModel1);
        when(timeRangeMapper.toModel(timeRangeEntity2)).thenReturn(timeRangeModel2);

        DaySchedule actualDaySchedule = dayScheduleMapper.toModel(dayScheduleEntity);

        verify(timeRangeMapper).toModel(same(timeRangeEntity1));
        verify(timeRangeMapper).toModel(same(timeRangeEntity2));
        verifyNoMoreInteractions(timeRangeMapper);
        assertEquals(expectedWorkDay, actualDaySchedule);
    }
}
