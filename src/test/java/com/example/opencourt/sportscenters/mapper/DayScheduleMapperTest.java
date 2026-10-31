package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.mapper.strategy.DayScheduleMappingStrategy;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class DayScheduleMapperTest {

    @Mock
    private TimeRangeMapper timeRangeMapper;

    @Mock
    private DayScheduleMappingStrategy dayOffStrategy;

    @Mock
    private DayScheduleMappingStrategy workDayStrategy;

    @Mock
    private DayScheduleMappingStrategy open24HoursStrategy;

    @Mock
    private DayScheduleMappingStrategy duplicateStrategy;

    private DayScheduleMapper dayScheduleMapper;

    @BeforeEach
    public void setUp() {
        when(dayOffStrategy.supportedType()).thenReturn(DayType.DAY_OFF);
        when(workDayStrategy.supportedType()).thenReturn(DayType.WORK_DAY);
        when(open24HoursStrategy.supportedType()).thenReturn(DayType.OPEN_24_HOURS);
        dayScheduleMapper = new DayScheduleMapper(
                timeRangeMapper, List.of(dayOffStrategy, workDayStrategy, open24HoursStrategy));
        clearInvocations(dayOffStrategy, workDayStrategy, open24HoursStrategy);
    }

    @Test
    public void shouldDelegateCreateRequestMappingToMatchingStrategy() {
        CreateDayScheduleRequest request = new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, List.of());
        DaySchedule expectedDaySchedule = new DayScheduleDayOff(null);
        when(dayOffStrategy.toModel(same(request))).thenReturn(expectedDaySchedule);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> dayScheduleMapper.toModel(request));

        assertSame(expectedDaySchedule, actualDaySchedule);
        verify(dayOffStrategy).toModel(same(request));
        verifyNoMoreInteractions(dayOffStrategy);
        verifyNoInteractions(workDayStrategy, open24HoursStrategy);
    }

    @Test
    public void shouldDelegateUpdateRequestMappingToMatchingStrategy() {
        UpdateDayScheduleRequest request =
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, List.of());
        DaySchedule expectedDaySchedule = new DayScheduleDayOff(null);
        when(dayOffStrategy.toModel(same(request))).thenReturn(expectedDaySchedule);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> dayScheduleMapper.toModel(request));

        assertSame(expectedDaySchedule, actualDaySchedule);
        verify(dayOffStrategy).toModel(same(request));
        verifyNoMoreInteractions(dayOffStrategy);
        verifyNoInteractions(workDayStrategy, open24HoursStrategy);
    }

    @Test
    public void shouldDelegateEntityMappingToMatchingStrategy() {
        DayScheduleEntity entity = new DayScheduleEntity(new SportsCenterEntity(), DayOfWeek.FRIDAY, DayType.WORK_DAY);
        TimeRange timeRange = new TimeRange(null, LocalTime.of(9, 0), LocalTime.of(18, 0));
        DaySchedule expectedDaySchedule = new DayScheduleWorkDay(null, List.of(timeRange));
        when(workDayStrategy.toModel(same(entity))).thenReturn(expectedDaySchedule);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> dayScheduleMapper.toModel(entity));

        assertSame(expectedDaySchedule, actualDaySchedule);
        verify(workDayStrategy).toModel(same(entity));
        verifyNoMoreInteractions(workDayStrategy);
        verifyNoInteractions(dayOffStrategy, open24HoursStrategy);
    }

    @Test
    public void shouldThrowIllegalStateExceptionWhenStrategyIsMissing() {
        List<DayScheduleMappingStrategy> strategies = List.of(dayOffStrategy, workDayStrategy);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> new DayScheduleMapper(timeRangeMapper, strategies));

        assertEquals("Could not find day schedule mapping strategy for type: OPEN_24_HOURS", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalStateExceptionWhenStrategiesHaveSameType() {
        when(duplicateStrategy.supportedType()).thenReturn(DayType.DAY_OFF);
        List<DayScheduleMappingStrategy> strategies =
                List.of(dayOffStrategy, duplicateStrategy, workDayStrategy, open24HoursStrategy);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> new DayScheduleMapper(timeRangeMapper, strategies));

        assertEquals("Multiple day schedule mapping strategies found for type: DAY_OFF", exception.getMessage());
    }

    @Test
    public void shouldMapDayOffToEntityWithoutRanges() {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        DayScheduleDayOff dayOffModel = new DayScheduleDayOff(null);
        DayOfWeek dayOfWeek = DayOfWeek.MONDAY;
        DayType dayType = DayType.DAY_OFF;

        DayScheduleEntity dayScheduleEntity = assertDoesNotThrow(
                () -> dayScheduleMapper.toEntity(dayOfWeek, dayOffModel, sportsCenterEntity));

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

        DayScheduleEntity dayScheduleEntity = assertDoesNotThrow(
                () -> dayScheduleMapper.toEntity(dayOfWeek, open24HoursModel, sportsCenterEntity));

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
        DayScheduleWorkDay workDayModel = new DayScheduleWorkDay(null, List.of(timeRangeModel1, timeRangeModel2));
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        DayOfWeek dayOfWeek = DayOfWeek.FRIDAY;
        DayType dayType = DayType.WORK_DAY;
        when(timeRangeMapper.toEntity(same(timeRangeModel1), any(DayScheduleEntity.class)))
                .thenReturn(timeRangeEntity1);
        when(timeRangeMapper.toEntity(same(timeRangeModel2), any(DayScheduleEntity.class)))
                .thenReturn(timeRangeEntity2);

        DayScheduleEntity dayScheduleEntity = assertDoesNotThrow(
                () -> dayScheduleMapper.toEntity(dayOfWeek, workDayModel, sportsCenterEntity));

        verify(timeRangeMapper).toEntity(same(timeRangeModel1), same(dayScheduleEntity));
        verify(timeRangeMapper).toEntity(same(timeRangeModel2), same(dayScheduleEntity));
        verifyNoMoreInteractions(timeRangeMapper);
        assertNull(dayScheduleEntity.getId());
        assertSame(sportsCenterEntity, dayScheduleEntity.getSportsCenter());
        assertEquals(dayOfWeek, dayScheduleEntity.getDayOfWeek());
        assertEquals(dayType, dayScheduleEntity.getDayType());
        assertEquals(timeRangeEntityList, dayScheduleEntity.getTimeRanges());
    }
}
