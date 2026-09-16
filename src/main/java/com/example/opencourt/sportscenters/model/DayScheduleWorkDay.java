package com.example.opencourt.sportscenters.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record DayScheduleWorkDay (
        UUID id,
        List<TimeRange> ranges
) implements DaySchedule {

    public DayScheduleWorkDay(UUID id, List<TimeRange> ranges) {
        this.id = id;
        checkValid(ranges);
        this.ranges = new ArrayList<>(ranges);
    }

    private void checkValid(List<TimeRange> checkRanges) {
        if (checkRanges == null) {
            throw new IllegalArgumentException("Time ranges should not be null");
        }
        if (checkRanges.isEmpty()) {
            throw new IllegalArgumentException("Time ranges should not be empty");
        }
        for (TimeRange range : checkRanges) {
            if (range == null) {
                throw new IllegalArgumentException("Time range in list should not be null");
            }
        }

        int[] rangeCountDeltaByMinute = new int[1441];
        for (TimeRange range : checkRanges) {
            rangeCountDeltaByMinute[range.startTime().toSecondOfDay() / 60]++;
            rangeCountDeltaByMinute[range.endTime().toSecondOfDay() / 60 + 1]--;
        }
        int cnt = 0;
        for (int i = 0; i <= 1440; i++) {
            cnt += rangeCountDeltaByMinute[i];
            if (cnt >= 2) {
                throw new IllegalArgumentException("Time ranges should not overlap");
            }
        }
    }

    @Override
    public DayType dayType() {
        return DayType.WORK_DAY;
    }

    @Override
    public List<TimeRange> ranges() {
        return List.copyOf(ranges);
    }
}
