package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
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
import java.util.UUID;

@Component
public class SportsCenterMapper {

    private final DayScheduleMapper dayScheduleMapper;

    private final CourtMapper courtMapper;

    private final CityMapper cityMapper;

    @Autowired
    public SportsCenterMapper(DayScheduleMapper dayScheduleMapper, CourtMapper courtMapper, CityMapper cityMapper) {
        this.dayScheduleMapper = dayScheduleMapper;
        this.courtMapper = courtMapper;
        this.cityMapper = cityMapper;
    }

    public SportsCenter toModel(CreateSportsCenterRequest sportsCenterRequest, City city,
                                Map<UUID, PreparedPhotoMetadata> metadataByTempId, Long ownerId) {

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
            courts.add(courtMapper.toModel(courtRequest, metadataByTempId));
        }

        return new SportsCenter(null, null, false, ownerId, sportsCenterRequest.name(), city,
                sportsCenterRequest.address(), weekSchedule, sportsCenterRequest.phone(), courts);
    }

    public SportsCenterEntity toEntity(SportsCenter sportsCenter) {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity(sportsCenter.name(),
                cityMapper.toEntity(sportsCenter.city()), sportsCenter.address(), sportsCenter.phone());
        sportsCenterEntity.setOwnerId(sportsCenter.ownerId());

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
                sportsCenterEntity.isApproved(), sportsCenterEntity.getOwnerId(), sportsCenterEntity.getName(),
                cityMapper.toModel(sportsCenterEntity.getCity()), sportsCenterEntity.getAddress(), weekSchedule,
                sportsCenterEntity.getPhone(), courts);
    }
}
