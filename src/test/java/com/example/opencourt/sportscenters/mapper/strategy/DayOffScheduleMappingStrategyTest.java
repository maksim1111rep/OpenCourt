package com.example.opencourt.sportscenters.mapper.strategy;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class DayOffScheduleMappingStrategyTest {

    private final DayOffScheduleMappingStrategy strategy = new DayOffScheduleMappingStrategy();

    @Test
    public void shouldSupportDayOffType() {
        DayType dayType = assertDoesNotThrow(strategy::supportedType);

        assertEquals(DayType.DAY_OFF, dayType);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenCreateRequestContainsTimeRanges() {
        CreateTimeRangeRequest timeRangeRequest = new CreateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(3, 10));
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of(timeRangeRequest);
        CreateDayScheduleRequest dayScheduleRequest =
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, timeRangeRequestList);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> strategy.toModel(dayScheduleRequest));

        assertEquals("Day off must not contain time ranges", exception.getMessage());
    }

    @Test
    public void shouldMapCreateRequestToModel() {
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of();
        CreateDayScheduleRequest dayScheduleRequest =
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, timeRangeRequestList);
        DaySchedule expectedDaySchedule = new DayScheduleDayOff(null);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleRequest));

        assertEquals(expectedDaySchedule, actualDaySchedule);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenUpdateRequestContainsTimeRanges() {
        UpdateTimeRangeRequest timeRangeRequest = new UpdateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(3, 10));
        UpdateDayScheduleRequest dayScheduleRequest =
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, List.of(timeRangeRequest));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> strategy.toModel(dayScheduleRequest));

        assertEquals("Day off must not contain time ranges", exception.getMessage());
    }

    @Test
    public void shouldMapUpdateRequestToModel() {
        UpdateDayScheduleRequest dayScheduleRequest =
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, List.of());
        DaySchedule expectedDaySchedule = new DayScheduleDayOff(null);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleRequest));

        assertEquals(expectedDaySchedule, actualDaySchedule);
    }

    @Test
    public void shouldMapEntityToModelWithId() {
        UUID dayScheduleId = UUID.randomUUID();
        DayScheduleEntity dayScheduleEntity =
                new DayScheduleEntity(new SportsCenterEntity(), DayOfWeek.MONDAY, DayType.DAY_OFF);
        ReflectionTestUtils.setField(dayScheduleEntity, "id", dayScheduleId);
        DayScheduleDayOff expectedDayOff = new DayScheduleDayOff(dayScheduleId);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleEntity));

        assertEquals(expectedDayOff, actualDaySchedule);
    }
}
