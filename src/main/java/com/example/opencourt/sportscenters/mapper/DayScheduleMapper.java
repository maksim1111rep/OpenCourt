package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.CreateTimeRangeRequest;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;

@Component
public class DayScheduleMapper {
    private final TimeRangeMapper timeRangeMapper;

    @Autowired
    public DayScheduleMapper(TimeRangeMapper timeRangeMapper) {
        this.timeRangeMapper = timeRangeMapper;
    }

    public DaySchedule toModel(CreateDayScheduleRequest dayScheduleRequest) {
        DayType type = dayScheduleRequest.dayType();
        List<CreateTimeRangeRequest> timeRangeRequests = dayScheduleRequest.ranges();
        DaySchedule daySchedule = switch (type) {
            case DAY_OFF:
                if (!timeRangeRequests.isEmpty()) {
                    throw new IllegalArgumentException("Day off must not contain time ranges");
                }
                yield new DayScheduleDayOff(null);
            case WORK_DAY:
                List<TimeRange> timeRanges = new ArrayList<>();
                for (CreateTimeRangeRequest timeRangeRequest : timeRangeRequests) {
                    timeRanges.add(timeRangeMapper.toModel(timeRangeRequest));
                }
                yield new DayScheduleWorkDay(null, timeRanges);
            case OPEN_24_HOURS:
                if (!timeRangeRequests.isEmpty()) {
                    throw new IllegalArgumentException("Open 24 hours day must not contain time ranges");
                }
                yield new DayScheduleOpen24Hours(null);
        };
        return daySchedule;
    }

    public DayScheduleEntity toEntity(
            DayOfWeek dayOfWeek, DaySchedule daySchedule, SportsCenterEntity sportsCenterEntity) {
        DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(
                sportsCenterEntity, dayOfWeek, daySchedule.dayType());
        for (TimeRange timeRange : daySchedule.ranges()) {
            TimeRangeEntity timeRangeEntity = timeRangeMapper.toEntity(timeRange, dayScheduleEntity);
            dayScheduleEntity.addTimeRange(timeRangeEntity);
        }
        return dayScheduleEntity;
    }
}
