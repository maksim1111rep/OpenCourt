package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class UniqueDayOfWeekValidator {

    public void validate(List<CreateDayScheduleRequest> dayScheduleRequests) {
        Set<DayOfWeek> dayOfWeeks = new HashSet<>();
        for (CreateDayScheduleRequest dayScheduleRequest : dayScheduleRequests) {
            if (dayOfWeeks.contains(dayScheduleRequest.dayOfWeek())) {
                throw new IllegalArgumentException("Days of week in request must be unique");
            }
            dayOfWeeks.add(dayScheduleRequest.dayOfWeek());
        }
    }
}
