package com.example.opencourt.sportscenters.controller.request.create;

import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record CreateTimeRangeRequest(
    @NotNull(message = "Start time must not be null")
    LocalTime startTime,

    @NotNull(message = "End time must not be null")
    LocalTime endTime
) {}
