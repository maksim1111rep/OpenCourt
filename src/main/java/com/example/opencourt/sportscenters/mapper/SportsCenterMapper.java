package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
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
            Map<CreatePhotoRequest, PreparedPhotoMetadata> preparedMetadataByPhotoRequest) {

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
            courts.add(courtMapper.toModel(courtRequest, preparedMetadataByPhotoRequest));
        }

        return new SportsCenter(
                null, null, sportsCenterRequest.name(), sportsCenterRequest.city(),
                sportsCenterRequest.address(), weekSchedule, sportsCenterRequest.phone(), courts);
    }

    public SportsCenterEntity toEntity(SportsCenter sportsCenter) {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity(sportsCenter.name(), sportsCenter.city(),
                sportsCenter.address(), sportsCenter.phone());

        WeekSchedule weekSchedule = sportsCenter.weekSchedule();
        Map<DayOfWeek, DaySchedule> dayScheduleMap = weekSchedule.schedule();
        for (Map.Entry<DayOfWeek, DaySchedule> entry : dayScheduleMap.entrySet()) {
            DayOfWeek dayOfWeek = entry.getKey();
            DaySchedule daySchedule = entry.getValue();
            DayScheduleEntity dayScheduleEntity =
                    dayScheduleMapper.toEntity(dayOfWeek, daySchedule, sportsCenterEntity);
            sportsCenterEntity.addDaySchedule(dayScheduleEntity);
        }

        List<Court> courts = sportsCenter.courts();
        for (Court court: courts) {
            CourtEntity courtEntity = courtMapper.toEntity(court, sportsCenterEntity);
            sportsCenterEntity.addCourt(courtEntity);
        }
        return sportsCenterEntity;
    }

    public SportsCenter toModel(SportsCenterEntity sportsCenterEntity) {
        Map<DayOfWeek, DaySchedule> dayScheduleMap = new HashMap<>();
        for (DayScheduleEntity dayScheduleEntity : sportsCenterEntity.getWeekSchedule()) {
            dayScheduleMap.put(dayScheduleEntity.getDayOfWeek(), dayScheduleMapper.toModel(dayScheduleEntity));
        }
        WeekSchedule weekSchedule = new WeekSchedule(dayScheduleMap);

        List<Court> courts = new ArrayList<>();
        for (CourtEntity courtEntity : sportsCenterEntity.getCourts()) {
            courts.add(courtMapper.toModel(courtEntity));
        }

        return new SportsCenter(sportsCenterEntity.getId(), sportsCenterEntity.getVersion(),
                sportsCenterEntity.getName(), sportsCenterEntity.getCity(), sportsCenterEntity.getAddress(),
                weekSchedule, sportsCenterEntity.getPhone(), courts);
    }
}
