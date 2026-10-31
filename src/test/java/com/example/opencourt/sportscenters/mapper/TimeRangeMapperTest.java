package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class TimeRangeMapperTest {
    private final TimeRangeMapper timeRangeMapper = new TimeRangeMapper();

    @Test
    public void shouldMapTimeRangeRequestToTimeRangeWhenAllGood() {
        CreateTimeRangeRequest timeRangeRequest = new CreateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(2, 10));
        TimeRange timeRange = assertDoesNotThrow(() -> timeRangeMapper.toModel(timeRangeRequest));
        assertEquals(null, timeRange.id());
        assertEquals(timeRangeRequest.startTime(), timeRange.startTime());
        assertEquals(timeRangeRequest.endTime(), timeRange.endTime());
    }

    @Test
    public void shouldMapUpdateTimeRangeRequestToModel() {
        LocalTime startTime = LocalTime.of(9, 30), endTime = LocalTime.of(11, 0);
        UpdateTimeRangeRequest request = new UpdateTimeRangeRequest(startTime, endTime);
        TimeRange expectedTimeRange = new TimeRange(null, startTime, endTime);

        TimeRange actualTimeRange = assertDoesNotThrow(() -> timeRangeMapper.toModel(request));

        assertEquals(expectedTimeRange, actualTimeRange);
    }

    @Test
    public void shouldMapTimeRangeToEntity() {
        LocalTime startTime = LocalTime.of(9, 30), endTime = LocalTime.of(11, 0);
        TimeRange timeRangeModel = new TimeRange(null, startTime, endTime);
        DayScheduleEntity dayScheduleEntity = new DayScheduleEntity();

        TimeRangeEntity timeRangeEntity = assertDoesNotThrow(
                () -> timeRangeMapper.toEntity(timeRangeModel, dayScheduleEntity));

        assertNull(timeRangeEntity.getId());
        assertSame(dayScheduleEntity, timeRangeEntity.getDaySchedule());
        assertEquals(startTime, timeRangeEntity.getStartTime());
        assertEquals(endTime, timeRangeEntity.getEndTime());
    }

    @Test
    public void shouldMapTimeRangeEntityToModelWithId() {
        UUID timeRangeId = UUID.randomUUID();
        LocalTime startTime = LocalTime.of(9, 30), endTime = LocalTime.of(11, 0);
        TimeRangeEntity timeRangeEntity = new TimeRangeEntity(new DayScheduleEntity(), startTime, endTime);
        ReflectionTestUtils.setField(timeRangeEntity, "id", timeRangeId);
        TimeRange expectedTimeRange = new TimeRange(timeRangeId, startTime, endTime);

        TimeRange actualTimeRange = assertDoesNotThrow(() -> timeRangeMapper.toModel(timeRangeEntity));

        assertEquals(expectedTimeRange, actualTimeRange);
    }
}
