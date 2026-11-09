package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.mapper.DayScheduleMapper;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class WeekScheduleEntitySynchronizer {

    private final DayScheduleMapper dayScheduleMapper;

    public WeekScheduleEntitySynchronizer(DayScheduleMapper dayScheduleMapper) {
        this.dayScheduleMapper = dayScheduleMapper;
    }

    public void synchronize(SportsCenterEntity currentEntity, WeekSchedule plannedSchedule) {
        Map<DayOfWeek, DayScheduleEntity> currentSchedulesByDay = new EnumMap<>(DayOfWeek.class);
        Map<UUID, DayScheduleEntity> currentSchedulesById = new HashMap<>();
        indexCurrentSchedule(currentEntity, currentSchedulesByDay, currentSchedulesById);
        validatePlannedSchedule(plannedSchedule, currentSchedulesById);

        Map<DayOfWeek, DayScheduleEntity> replacementsByDay = new EnumMap<>(DayOfWeek.class);
        for (Map.Entry<DayOfWeek, DaySchedule> entry : plannedSchedule.schedule().entrySet()) {
            DayOfWeek plannedDayOfWeek = entry.getKey();
            DaySchedule plannedDaySchedule = entry.getValue();

            if (plannedDaySchedule.id() == null) {
                replacementsByDay.put(plannedDayOfWeek,
                        dayScheduleMapper.toEntity(plannedDayOfWeek, plannedDaySchedule, currentEntity));
            }
        }

        for (Map.Entry<DayOfWeek, DayScheduleEntity> replacement : replacementsByDay.entrySet()) {
            currentEntity.removeDaySchedule(currentSchedulesByDay.get(replacement.getKey()));
            currentEntity.addDaySchedule(replacement.getValue());
        }
    }

    private void indexCurrentSchedule(SportsCenterEntity currentEntity,
                                      Map<DayOfWeek, DayScheduleEntity> currentSchedulesByDay,
                                      Map<UUID, DayScheduleEntity> currentSchedulesById) {

        for (DayScheduleEntity currentSchedule : currentEntity.getWeekSchedule()) {
            if (currentSchedule.getId() == null ||
                    currentSchedulesByDay.putIfAbsent(currentSchedule.getDayOfWeek(), currentSchedule) != null ||
                    currentSchedulesById.putIfAbsent(currentSchedule.getId(), currentSchedule) != null) {
                throw new IllegalStateException(
                        "Current week schedule must contain exactly one persisted schedule for each day of week");
            }
        }

        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            if (!currentSchedulesByDay.containsKey(dayOfWeek)) {
                throw new IllegalStateException(
                        "Current week schedule must contain exactly one persisted schedule for each day of week");
            }
        }
    }

    private void validatePlannedSchedule(WeekSchedule plannedSchedule,
                                         Map<UUID, DayScheduleEntity> currentSchedulesById) {
        for (Map.Entry<DayOfWeek, DaySchedule> entry : plannedSchedule.schedule().entrySet()) {
            DayOfWeek plannedDayOfWeek = entry.getKey();
            DaySchedule plannedDaySchedule = entry.getValue();

            if (plannedDaySchedule.id() == null) {
                continue;
            }

            DayScheduleEntity currentDaySchedule = currentSchedulesById.get(plannedDaySchedule.id());
            if (currentDaySchedule == null || currentDaySchedule.getDayOfWeek() != plannedDayOfWeek) {
                throw new IllegalStateException("Planned day schedule does not belong to the current day: "
                        + plannedDaySchedule.id());
            }

            if (plannedDaySchedule.dayType() != currentDaySchedule.getDayType()
                    || !timeRanges(plannedDaySchedule).equals(timeRanges(currentDaySchedule))) {
                throw new IllegalStateException("Existing day schedule must not change: " + plannedDaySchedule.id());
            }
        }
    }

    private Set<TimeRangeState> timeRanges(DaySchedule daySchedule) {
        Set<TimeRangeState> ranges = new HashSet<>();
        for (TimeRange range : daySchedule.ranges()) {
            ranges.add(new TimeRangeState(range.id(), range.startTime(), range.endTime()));
        }
        return ranges;
    }

    private Set<TimeRangeState> timeRanges(DayScheduleEntity daySchedule) {
        Set<TimeRangeState> ranges = new HashSet<>();
        for (TimeRangeEntity range : daySchedule.getTimeRanges()) {
            ranges.add(new TimeRangeState(range.getId(), range.getStartTime(), range.getEndTime()));
        }
        return ranges;
    }

    private record TimeRangeState(UUID id, LocalTime startTime, LocalTime endTime) {
    }
}
