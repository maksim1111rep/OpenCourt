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
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class WorkDayScheduleMappingStrategy implements DayScheduleMappingStrategy {

    private final TimeRangeMapper timeRangeMapper;

    public WorkDayScheduleMappingStrategy(TimeRangeMapper timeRangeMapper) {
        this.timeRangeMapper = timeRangeMapper;
    }

    @Override
    public DayType supportedType() {
        return DayType.WORK_DAY;
    }

    @Override
    public DaySchedule toModel(CreateDayScheduleRequest request) {
        List<TimeRange> timeRanges = new ArrayList<>();
        for (CreateTimeRangeRequest timeRangeRequest : request.ranges()) {
            timeRanges.add(timeRangeMapper.toModel(timeRangeRequest));
        }
        return new DayScheduleWorkDay(null, timeRanges);
    }

    @Override
    public DaySchedule toModel(UpdateDayScheduleRequest request) {
        List<TimeRange> timeRanges = new ArrayList<>();
        for (UpdateTimeRangeRequest timeRangeRequest : request.ranges()) {
            timeRanges.add(timeRangeMapper.toModel(timeRangeRequest));
        }
        return new DayScheduleWorkDay(null, timeRanges);
    }

    @Override
    public DaySchedule toModel(DayScheduleEntity entity) {
        List<TimeRange> timeRanges = new ArrayList<>();
        for (TimeRangeEntity timeRangeEntity : entity.getTimeRanges()) {
            timeRanges.add(timeRangeMapper.toModel(timeRangeEntity));
        }
        return new DayScheduleWorkDay(entity.getId(), timeRanges);
    }
}
