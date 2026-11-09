package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.springframework.stereotype.Component;

@Component
public class TimeRangeMapper {
    public TimeRange toModel(CreateTimeRangeRequest timeRangeRequest) {
        return new TimeRange(null, timeRangeRequest.startTime(), timeRangeRequest.endTime());
    }

    public TimeRange toModel(UpdateTimeRangeRequest timeRangeRequest) {
        return new TimeRange(null, timeRangeRequest.startTime(), timeRangeRequest.endTime());
    }

    public TimeRangeEntity toEntity(TimeRange timeRange, DayScheduleEntity dayScheduleEntity) {
        return new TimeRangeEntity(dayScheduleEntity, timeRange.startTime(), timeRange.endTime());
    }

    public TimeRange toModel(TimeRangeEntity timeRangeEntity) {
        return new TimeRange(timeRangeEntity.getId(), timeRangeEntity.getStartTime(), timeRangeEntity.getEndTime());
    }
}
