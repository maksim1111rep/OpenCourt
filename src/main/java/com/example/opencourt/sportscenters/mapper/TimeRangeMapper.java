package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.TimeRange;
import org.springframework.stereotype.Component;

@Component
public class TimeRangeMapper {
    public TimeRange toModel(CreateTimeRangeRequest timeRangeRequest) {
        return new TimeRange(null, timeRangeRequest.startTime(), timeRangeRequest.endTime());
    }
}
