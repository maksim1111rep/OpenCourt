package com.example.opencourt.sportscenters.controller.request.create;

import com.example.opencourt.sportscenters.model.DayType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.util.List;

public record CreateDayScheduleRequest (
    @NotNull(message = "Day of week must not be null")
    DayOfWeek dayOfWeek,

    @NotNull(message = "Day type must not be null")
    DayType dayType,

    @Valid
    @NotNull(message = "List of time range requests must not be null")
    List<@NotNull(message = "Create time range request must not be null") CreateTimeRangeRequest> ranges
) {
    @Override
    public List<CreateTimeRangeRequest> ranges() {
        return List.copyOf(ranges);
    }
}
