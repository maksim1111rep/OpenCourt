package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.mapper.strategy.DayScheduleMappingStrategy;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class DayScheduleMapper {
    private final TimeRangeMapper timeRangeMapper;
    private final Map<DayType, DayScheduleMappingStrategy> strategiesByType;

    @Autowired
    public DayScheduleMapper(TimeRangeMapper timeRangeMapper, List<DayScheduleMappingStrategy> strategies) {
        this.timeRangeMapper = timeRangeMapper;
        this.strategiesByType = createStrategiesByType(strategies);
    }

    public DaySchedule toModel(CreateDayScheduleRequest request) {
        return strategiesByType.get(request.dayType()).toModel(request);
    }

    public DaySchedule toModel(UpdateDayScheduleRequest request) {
        return strategiesByType.get(request.dayType()).toModel(request);
    }

    public DayScheduleEntity toEntity(
            DayOfWeek dayOfWeek, DaySchedule daySchedule, SportsCenterEntity sportsCenterEntity) {
        DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(
                sportsCenterEntity, dayOfWeek, daySchedule.dayType());
        for (TimeRange timeRange : daySchedule.ranges()) {
            TimeRangeEntity timeRangeEntity = timeRangeMapper.toEntity(timeRange, dayScheduleEntity);
            dayScheduleEntity.addTimeRange(timeRangeEntity);
        }
        return dayScheduleEntity;
    }

    public DaySchedule toModel(DayScheduleEntity entity) {
        return strategiesByType.get(entity.getDayType()).toModel(entity);
    }

    private static Map<DayType, DayScheduleMappingStrategy> createStrategiesByType(
            List<DayScheduleMappingStrategy> strategies) {
        Map<DayType, DayScheduleMappingStrategy> strategiesByType = new EnumMap<>(DayType.class);
        for (DayScheduleMappingStrategy strategy : strategies) {
            DayType type = strategy.supportedType();
            if (strategiesByType.putIfAbsent(type, strategy) != null) {
                throw new IllegalStateException("Multiple day schedule mapping strategies found for type: " + type);
            }
        }
        for (DayType type : DayType.values()) {
            if (!strategiesByType.containsKey(type)) {
                throw new IllegalStateException("Could not find day schedule mapping strategy for type: " + type);
            }
        }
        return Map.copyOf(strategiesByType);
    }
}
