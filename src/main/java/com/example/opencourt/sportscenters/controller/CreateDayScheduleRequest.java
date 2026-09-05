package com.example.opencourt.sportscenters.controller;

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
    @NotNull
    List<CreateTimeRangeRequest> ranges
) {
    @Override
    public List<CreateTimeRangeRequest> ranges() {
        return List.copyOf(ranges);
    }
}
