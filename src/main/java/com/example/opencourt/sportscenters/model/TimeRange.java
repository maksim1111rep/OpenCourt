package com.example.opencourt.sportscenters.model;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;
import java.util.UUID;

public record TimeRange(
        UUID id,

        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime,

        @JsonFormat(pattern = "HH:mm")
        LocalTime endTime
) {

    public TimeRange(UUID id, LocalTime startTime, LocalTime endTime) {
        this.id = id;
        checkValidTimes(startTime, endTime);
        this.startTime = startTime;
        this.endTime = endTime;
    }

    private void checkValidTimes(LocalTime checkStartTime, LocalTime checkEndTime) {
        if (checkStartTime == null) {
            throw new IllegalArgumentException("Start time must not be null");
        }
        if (checkEndTime == null) {
            throw new IllegalArgumentException("End time must not be null");
        }
        if (checkStartTime.equals(checkEndTime) || checkStartTime.isAfter(checkEndTime)) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
    }
}
