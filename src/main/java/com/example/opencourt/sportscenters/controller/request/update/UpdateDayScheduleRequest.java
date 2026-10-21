package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.model.DayType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.util.List;

public record UpdateDayScheduleRequest(
    @NotNull(message = "Day of week must not be null")
    DayOfWeek dayOfWeek,

    @NotNull(message = "Day type must not be null")
    DayType dayType,

    @Valid
    @NotNull(message = "List of time range requests must not be null")
    List<@NotNull(message = "Update time range request must not be null") UpdateTimeRangeRequest> ranges
) {
    @Override
    public List<UpdateTimeRangeRequest> ranges() {
        return List.copyOf(ranges);
    }
}
