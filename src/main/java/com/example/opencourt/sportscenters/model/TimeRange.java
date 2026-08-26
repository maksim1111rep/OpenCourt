package com.example.opencourt.sportscenters.model;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

public record TimeRange(
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime,

        @JsonFormat(pattern = "HH:mm")
        LocalTime endTime
) implements Comparable<TimeRange> {

    public TimeRange(LocalTime startTime, LocalTime endTime) {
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

    @Override
    public int compareTo(TimeRange range) {
        if (startTime.equals(range.startTime)) {
            return endTime.compareTo(range.endTime);
        }
        return startTime.compareTo(range.startTime);
    }
}
