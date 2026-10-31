package com.example.opencourt.sportscenters.mapper.strategy;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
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

public class Open24HoursScheduleMappingStrategyTest {

    private final Open24HoursScheduleMappingStrategy strategy = new Open24HoursScheduleMappingStrategy();

    @Test
    public void shouldSupportOpen24HoursType() {
        DayType result = assertDoesNotThrow(strategy::supportedType);

        assertEquals(DayType.OPEN_24_HOURS, result);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenCreateRequestContainsTimeRanges() {
        CreateTimeRangeRequest timeRangeRequest = new CreateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(3, 10));
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of(timeRangeRequest);
        CreateDayScheduleRequest dayScheduleRequest =
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, timeRangeRequestList);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> strategy.toModel(dayScheduleRequest));

        assertEquals("Open 24 hours day must not contain time ranges", exception.getMessage());
    }

    @Test
    public void shouldMapCreateRequestToModel() {
        List<CreateTimeRangeRequest> timeRangeRequestList = List.of();
        CreateDayScheduleRequest dayScheduleRequest =
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, timeRangeRequestList);
        DaySchedule expectedDaySchedule = new DayScheduleOpen24Hours(null);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleRequest));

        assertEquals(expectedDaySchedule, actualDaySchedule);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenUpdateRequestContainsTimeRanges() {
        UpdateTimeRangeRequest timeRangeRequest = new UpdateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(3, 10));
        UpdateDayScheduleRequest dayScheduleRequest =
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, List.of(timeRangeRequest));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> strategy.toModel(dayScheduleRequest));

        assertEquals("Open 24 hours day must not contain time ranges", exception.getMessage());
    }

    @Test
    public void shouldMapUpdateRequestToModel() {
        UpdateDayScheduleRequest dayScheduleRequest =
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, List.of());
        DaySchedule expectedDaySchedule = new DayScheduleOpen24Hours(null);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleRequest));

        assertEquals(expectedDaySchedule, actualDaySchedule);
    }

    @Test
    public void shouldMapEntityToModelWithId() {
        UUID dayScheduleId = UUID.randomUUID();
        DayScheduleEntity dayScheduleEntity =
                new DayScheduleEntity(new SportsCenterEntity(), DayOfWeek.TUESDAY, DayType.OPEN_24_HOURS);
        ReflectionTestUtils.setField(dayScheduleEntity, "id", dayScheduleId);
        DayScheduleOpen24Hours expectedOpen24Hours = new DayScheduleOpen24Hours(dayScheduleId);

        DaySchedule actualDaySchedule = assertDoesNotThrow(() -> strategy.toModel(dayScheduleEntity));

        assertEquals(expectedOpen24Hours, actualDaySchedule);
    }
}
