package com.example.opencourt.sportscenters.model;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.Map;

public record WeekSchedule(Map<DayOfWeek, DaySchedule> schedule) {

    public WeekSchedule(Map<DayOfWeek, DaySchedule> schedule) {
        checkValid(schedule);
        this.schedule = new EnumMap<>(schedule);
    }

    @Override
    public Map<DayOfWeek, DaySchedule> schedule() {
        return new EnumMap<>(schedule);
    }

    private void checkValid(Map<DayOfWeek, DaySchedule> checkSchedule) {
        if (checkSchedule == null) {
            throw new IllegalArgumentException("Schedule must not be null");
        }
        for (DayOfWeek day : DayOfWeek.values()) {
            if (!checkSchedule.containsKey(day)) {
                throw new IllegalArgumentException(String.format("Schedule does not contain %s", day.toString()));
            }
        }
        for (DayOfWeek day : checkSchedule.keySet()) {
            if (day == null) {
                throw new IllegalArgumentException("Schedule must not contain null day");
            }
            if (checkSchedule.get(day) == null) {
                throw new IllegalArgumentException(
                        String.format("Schedule of the %s must not be null", day.toString()));
            }
        }
    }
}
