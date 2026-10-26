package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

@Component
public class UniqueDayOfWeekValidator {

    public void validate(CreateSportsCenterRequest request) {
        validateDays(request.weekSchedule(), CreateDayScheduleRequest::dayOfWeek);
    }

    public void validate(PatchSportsCenterRequest request) {
        if (request.getWeekSchedule().isEmpty()) {
            return;
        }
        validateDays(request.getWeekSchedule().getValue(), UpdateDayScheduleRequest::dayOfWeek);
    }

    private <T> void validateDays(List<T> dayScheduleRequests, Function<T, DayOfWeek> dayExtractor) {
        Set<DayOfWeek> dayOfWeeks = new HashSet<>();
        for (T dayScheduleRequest : dayScheduleRequests) {
            DayOfWeek dayOfWeek = dayExtractor.apply(dayScheduleRequest);
            if (!dayOfWeeks.add(dayOfWeek)) {
                throw new IllegalArgumentException("Days of week in request must be unique");
            }
        }
    }
}
