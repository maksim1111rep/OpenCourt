package com.example.opencourt.sportscenters.model;

import java.util.List;
import java.util.UUID;

public record DayScheduleDayOff (
        UUID id
) implements DaySchedule {

    @Override
    public DayType dayType() {
        return DayType.DAY_OFF;
    }

    @Override
    public List<TimeRange> ranges() {
        return List.of();
    }
}
