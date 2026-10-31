package com.example.opencourt.sportscenters.mapper.strategy;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;

public interface DayScheduleMappingStrategy {

    DayType supportedType();

    DaySchedule toModel(CreateDayScheduleRequest request);

    DaySchedule toModel(UpdateDayScheduleRequest request);

    DaySchedule toModel(DayScheduleEntity entity);
}
