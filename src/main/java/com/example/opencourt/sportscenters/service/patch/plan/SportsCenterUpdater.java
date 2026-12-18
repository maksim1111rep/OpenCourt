package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class SportsCenterUpdater {

    private final WeekScheduleUpdater weekScheduleUpdater;
    private final CourtListUpdater courtListUpdater;

    public SportsCenterUpdater(WeekScheduleUpdater weekScheduleUpdater, CourtListUpdater courtListUpdater) {
        this.weekScheduleUpdater = weekScheduleUpdater;
        this.courtListUpdater = courtListUpdater;
    }

    public SportsCenter update(SportsCenter currentSportsCenter, PatchSportsCenterRequest request,
                               Map<UUID, PreparedPhotoMetadata> metadataByTempId) {
        WeekSchedule weekSchedule = updateWeekSchedule(currentSportsCenter, request);
        List<Court> courts = updateCourts(currentSportsCenter, request, metadataByTempId);

        return new SportsCenter(currentSportsCenter.id(), currentSportsCenter.version(), currentSportsCenter.approved(),
                currentSportsCenter.ownerId(),
                updatedValue(request.getName(), currentSportsCenter.name()),
                updatedValue(request.getCity(), currentSportsCenter.city()),
                updatedValue(request.getAddress(), currentSportsCenter.address()), weekSchedule,
                updatedValue(request.getPhone(), currentSportsCenter.phone()), courts);
    }

    private WeekSchedule updateWeekSchedule(SportsCenter currentSportsCenter, PatchSportsCenterRequest request) {
        if (request.getWeekSchedule().isEmpty()) {
            return currentSportsCenter.weekSchedule();
        }
        return weekScheduleUpdater.update(currentSportsCenter.weekSchedule(), request.getWeekSchedule().getValue());
    }

    private List<Court> updateCourts(SportsCenter currentSportsCenter, PatchSportsCenterRequest request,
                                     Map<UUID, PreparedPhotoMetadata> metadataByTempId) {
        if (request.getCourts().isEmpty()) {
            return currentSportsCenter.courts();
        }
        return courtListUpdater.update(currentSportsCenter.courts(), request.getCourts().getValue(),
                metadataByTempId);
    }

    private static <T> T updatedValue(PatchField<T> field, T currentValue) {
        return field.isPresent() ? field.getValue() : currentValue;
    }
}
