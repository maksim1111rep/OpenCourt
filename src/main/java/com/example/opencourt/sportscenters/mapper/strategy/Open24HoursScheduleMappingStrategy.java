package com.example.opencourt.sportscenters.mapper.strategy;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import org.springframework.stereotype.Component;

@Component
public class Open24HoursScheduleMappingStrategy implements DayScheduleMappingStrategy {

    @Override
    public DayType supportedType() {
        return DayType.OPEN_24_HOURS;
    }

    @Override
    public DaySchedule toModel(CreateDayScheduleRequest request) {
        if (!request.ranges().isEmpty()) {
            throw new IllegalArgumentException("Open 24 hours day must not contain time ranges");
        }
        return new DayScheduleOpen24Hours(null);
    }

    @Override
    public DaySchedule toModel(UpdateDayScheduleRequest request) {
        if (!request.ranges().isEmpty()) {
            throw new IllegalArgumentException("Open 24 hours day must not contain time ranges");
        }
        return new DayScheduleOpen24Hours(null);
    }

    @Override
    public DaySchedule toModel(DayScheduleEntity entity) {
        return new DayScheduleOpen24Hours(entity.getId());
    }
}
