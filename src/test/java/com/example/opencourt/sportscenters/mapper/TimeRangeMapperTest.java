package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.TimeRange;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

public class TimeRangeMapperTest {
    private final TimeRangeMapper timeRangeMapper = new TimeRangeMapper();

    @Test
    public void shouldMapTimeRangeRequestToTimeRangeWhenAllGood() {
        CreateTimeRangeRequest timeRangeRequest = new CreateTimeRangeRequest(
                LocalTime.of(1, 10), LocalTime.of(2, 10));
        TimeRange timeRange = assertDoesNotThrow(() -> timeRangeMapper.toModel(timeRangeRequest));
        assertEquals(null, timeRange.id());
        assertEquals(timeRangeRequest.startTime(), timeRange.startTime());
        assertEquals(timeRangeRequest.endTime(), timeRange.endTime());
    }

}
