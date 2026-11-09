package com.example.opencourt.sportscenters.mapper.strategy;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import org.springframework.stereotype.Component;

@Component
public class DayOffScheduleMappingStrategy implements DayScheduleMappingStrategy {

    @Override
    public DayType supportedType() {
        return DayType.DAY_OFF;
    }

    @Override
    public DaySchedule toModel(CreateDayScheduleRequest request) {
        if (!request.ranges().isEmpty()) {
            throw new IllegalArgumentException("Day off must not contain time ranges");
        }
        return new DayScheduleDayOff(null);
    }

    @Override
    public DaySchedule toModel(UpdateDayScheduleRequest request) {
        if (!request.ranges().isEmpty()) {
            throw new IllegalArgumentException("Day off must not contain time ranges");
        }
        return new DayScheduleDayOff(null);
    }

    @Override
    public DaySchedule toModel(DayScheduleEntity entity) {
        return new DayScheduleDayOff(entity.getId());
    }
}
