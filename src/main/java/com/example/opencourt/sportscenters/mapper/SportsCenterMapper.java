package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class SportsCenterMapper {

    private final DayScheduleMapper dayScheduleMapper;

    private final CourtMapper courtMapper;

    @Autowired
    public SportsCenterMapper(DayScheduleMapper dayScheduleMapper, CourtMapper courtMapper) {
        this.dayScheduleMapper = dayScheduleMapper;
        this.courtMapper = courtMapper;
    }

    public SportsCenter toModel(
            CreateSportsCenterRequest sportsCenterRequest,
            Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest) {

        Map<DayOfWeek, DaySchedule> dayScheduleMap = new HashMap<>();
        for (CreateDayScheduleRequest dayScheduleRequest : sportsCenterRequest.weekSchedule()) {
            DaySchedule daySchedule = dayScheduleMapper.toModel(dayScheduleRequest);
            dayScheduleMap.put(dayScheduleRequest.dayOfWeek(), daySchedule);
        }
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            if (dayScheduleMap.get(dayOfWeek) == null) {
                dayScheduleMap.put(dayOfWeek, new DayScheduleDayOff(null));
            }
        }
        WeekSchedule weekSchedule = new WeekSchedule(dayScheduleMap);

        List<Court> courts = new ArrayList<>();
        for (CreateCourtRequest courtRequest : sportsCenterRequest.courts()) {
            courts.add(courtMapper.toModel(courtRequest, preparedUploadByPhotoRequest));
        }

        return new SportsCenter(
                null, sportsCenterRequest.name(), sportsCenterRequest.city(), sportsCenterRequest.address(),
                weekSchedule, sportsCenterRequest.phone(), courts);
    }

    public SportsCenterEntity toEntity(SportsCenter sportsCenter) {
        return new SportsCenterEntity(sportsCenter.name(), sportsCenter.city(), sportsCenter.address(),
                sportsCenter.phone());
    }
}
