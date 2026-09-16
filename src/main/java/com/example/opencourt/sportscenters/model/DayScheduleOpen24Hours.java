package com.example.opencourt.sportscenters.model;

import java.util.List;
import java.util.UUID;

public record DayScheduleOpen24Hours (
        UUID id
) implements DaySchedule {

    @Override
    public DayType dayType() {
        return DayType.OPEN_24_HOURS;
    }

    @Override
    public List<TimeRange> ranges() {
        return List.of();
    }
}
