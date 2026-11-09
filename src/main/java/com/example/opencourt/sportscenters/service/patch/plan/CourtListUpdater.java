package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.mapper.CourtMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.service.exception.CourtNotFoundException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class CourtListUpdater {

    private final CourtUpdater courtUpdater;
    private final CourtMapper courtMapper;

    public CourtListUpdater(CourtUpdater courtUpdater, CourtMapper courtMapper) {
        this.courtUpdater = courtUpdater;
        this.courtMapper = courtMapper;
    }

    public List<Court> update(List<Court> currentCourts, PatchCourtsRequest request,
                              Map<UUID, PreparedPhotoMetadata> metadataByTempId) {
        Map<UUID, Court> currentCourtsById = new HashMap<>();
        for (Court court : currentCourts) {
            currentCourtsById.put(court.id(), court);
        }

        Set<UUID> deletedCourtIds = new HashSet<>(request.getDelete());
        for (UUID deletedCourtId : deletedCourtIds) {
            if (!currentCourtsById.containsKey(deletedCourtId)) {
                throw new CourtNotFoundException(deletedCourtId);
            }
        }

        Map<UUID, Court> updatedCourtsById = new HashMap<>();
        for (UpdateCourtRequest updateRequest : request.getUpdate()) {
            updatedCourtsById.put(updateRequest.getId(),
                    courtUpdater.update(updateRequest, currentCourtsById, metadataByTempId));
        }

        List<Court> courts = new ArrayList<>();
        for (Court currentCourt : currentCourts) {
            if (deletedCourtIds.contains(currentCourt.id())) {
                continue;
            }
            courts.add(updatedCourtsById.getOrDefault(currentCourt.id(), currentCourt));
        }
        for (CreateCourtRequest createRequest : request.getCreate()) {
            courts.add(courtMapper.toModel(createRequest, metadataByTempId));
        }
        return courts;
    }
}
