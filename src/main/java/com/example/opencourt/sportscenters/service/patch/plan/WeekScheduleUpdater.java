package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.mapper.DayScheduleMapper;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class WeekScheduleUpdater {

    private final DayScheduleMapper dayScheduleMapper;

    public WeekScheduleUpdater(DayScheduleMapper dayScheduleMapper) {
        this.dayScheduleMapper = dayScheduleMapper;
    }

    public WeekSchedule update(WeekSchedule currentSchedule, List<UpdateDayScheduleRequest> requests) {
        Map<DayOfWeek, DaySchedule> updatedSchedule = new EnumMap<>(currentSchedule.schedule());
        for (UpdateDayScheduleRequest request : requests) {
            updatedSchedule.put(request.dayOfWeek(), dayScheduleMapper.toModel(request));
        }
        return new WeekSchedule(updatedSchedule);
    }
}
