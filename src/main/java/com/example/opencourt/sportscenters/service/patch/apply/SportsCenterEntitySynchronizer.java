package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.sportscenters.mapper.CourtMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class SportsCenterEntitySynchronizer {

    private final WeekScheduleEntitySynchronizer weekScheduleEntitySynchronizer;
    private final CourtEntitySynchronizer courtEntitySynchronizer;
    private final CourtMapper courtMapper;
    private final CityMapper cityMapper;

    public SportsCenterEntitySynchronizer(WeekScheduleEntitySynchronizer weekScheduleEntitySynchronizer,
                                          CourtEntitySynchronizer courtEntitySynchronizer, CourtMapper courtMapper,
                                          CityMapper cityMapper) {
        this.weekScheduleEntitySynchronizer = weekScheduleEntitySynchronizer;
        this.courtEntitySynchronizer = courtEntitySynchronizer;
        this.courtMapper = courtMapper;
        this.cityMapper = cityMapper;
    }

    public List<String> synchronize(SportsCenterEntity currentEntity, SportsCenter plannedSportsCenter) {
        validateSportsCenterId(currentEntity, plannedSportsCenter);

        Map<UUID, CourtEntity> currentCourtsById = indexCurrentCourts(currentEntity);
        validatePlannedCourts(plannedSportsCenter.courts(), currentCourtsById);
        List<CourtEntity> newCourtEntities = mapNewCourts(currentEntity, plannedSportsCenter.courts());

        updateFields(currentEntity, plannedSportsCenter);
        if (!currentEntity.getCity().getId().equals(plannedSportsCenter.city().id())) {
            currentEntity.setCity(cityMapper.toEntity(plannedSportsCenter.city()));
        }
        weekScheduleEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter.weekSchedule());

        List<String> imageKeysToDelete = new ArrayList<>();
        Set<UUID> retainedCourtIds = new HashSet<>();
        for (Court plannedCourt : plannedSportsCenter.courts()) {
            if (plannedCourt.id() != null) {
                imageKeysToDelete.addAll(
                        courtEntitySynchronizer.synchronize(currentCourtsById.get(plannedCourt.id()), plannedCourt));
                retainedCourtIds.add(plannedCourt.id());
            }
        }
        for (CourtEntity newCourtEntity : newCourtEntities) {
            currentEntity.addCourt(newCourtEntity);
        }
        for (CourtEntity currentCourt : currentCourtsById.values()) {
            if (!retainedCourtIds.contains(currentCourt.getId())) {
                for (PhotoEntity photo : currentCourt.getPhotos()) {
                    imageKeysToDelete.add(photo.getName());
                }
                currentEntity.removeCourt(currentCourt);
            }
        }
        return imageKeysToDelete;
    }

    private void validateSportsCenterId(SportsCenterEntity currentEntity, SportsCenter plannedSportsCenter) {
        if (plannedSportsCenter.id() == null || !plannedSportsCenter.id().equals(currentEntity.getId())) {
            throw new IllegalStateException("Planned sports center ID must match the current sports center ID");
        }
    }

    private Map<UUID, CourtEntity> indexCurrentCourts(SportsCenterEntity currentEntity) {
        Map<UUID, CourtEntity> currentCourtsById = new HashMap<>();
        for (CourtEntity currentCourt : currentEntity.getCourts()) {
            if (currentCourt.getId() == null
                    || currentCourtsById.putIfAbsent(currentCourt.getId(), currentCourt) != null) {
                throw new IllegalStateException("Current sports center courts must have unique persisted IDs");
            }
        }
        return currentCourtsById;
    }

    private void validatePlannedCourts(List<Court> plannedCourts, Map<UUID, CourtEntity> currentCourtsById) {
        Set<UUID> plannedCourtIds = new HashSet<>();
        for (Court plannedCourt : plannedCourts) {
            if (plannedCourt.id() == null) {
                continue;
            }
            if (!plannedCourtIds.add(plannedCourt.id())) {
                throw new IllegalStateException("Planned sports center contains duplicate court ID: "
                        + plannedCourt.id());
            }
            if (!currentCourtsById.containsKey(plannedCourt.id())) {
                throw new IllegalStateException("Planned court does not belong to the current sports center: "
                        + plannedCourt.id());
            }
        }
    }

    private List<CourtEntity> mapNewCourts(SportsCenterEntity currentEntity, List<Court> plannedCourts) {
        List<CourtEntity> newCourtEntities = new ArrayList<>();
        for (Court plannedCourt : plannedCourts) {
            if (plannedCourt.id() == null) {
                newCourtEntities.add(courtMapper.toEntity(plannedCourt, currentEntity));
            }
        }
        return newCourtEntities;
    }

    private void updateFields(SportsCenterEntity currentEntity, SportsCenter plannedSportsCenter) {
        currentEntity.setName(plannedSportsCenter.name());
        currentEntity.setAddress(plannedSportsCenter.address());
        currentEntity.setPhone(plannedSportsCenter.phone());
    }
}
