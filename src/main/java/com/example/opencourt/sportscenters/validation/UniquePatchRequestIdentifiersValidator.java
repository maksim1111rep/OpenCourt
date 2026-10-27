package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class UniquePatchRequestIdentifiersValidator {

    private static final String DUPLICATE_COURT_IDS_MESSAGE =
            "Court IDs in patch request must be unique";
    private static final String DUPLICATE_PHOTO_IDS_MESSAGE =
            "Existing photo IDs in patch request must be unique";

    public void validate(PatchSportsCenterRequest request) {
        if (request.getCourts().isEmpty()) {
            return;
        }

        PatchCourtsRequest courtsRequest = request.getCourts().getValue();
        validateCourtIds(courtsRequest);
        validatePhotoIds(courtsRequest.getUpdate());
    }

    private void validateCourtIds(PatchCourtsRequest courtsRequest) {
        Set<UUID> courtIds = new HashSet<>();
        for (UpdateCourtRequest courtRequest : courtsRequest.getUpdate()) {
            if (!courtIds.add(courtRequest.getId())) {
                throw new IllegalArgumentException(DUPLICATE_COURT_IDS_MESSAGE);
            }
        }
        for (UUID courtId : courtsRequest.getDelete()) {
            if (!courtIds.add(courtId)) {
                throw new IllegalArgumentException(DUPLICATE_COURT_IDS_MESSAGE);
            }
        }
    }

    private void validatePhotoIds(List<UpdateCourtRequest> courtRequests) {
        Set<UUID> photoIds = new HashSet<>();
        for (UpdateCourtRequest courtRequest : courtRequests) {
            PatchField<List<PatchPhotoRequest>> photos = courtRequest.getPhotos();
            if (photos.isEmpty()) {
                continue;
            }
            for (PatchPhotoRequest photoRequest : photos.getValue()) {
                PatchField<UUID> photoId = photoRequest.getId();
                if (photoId.isPresent() && !photoIds.add(photoId.getValue())) {
                    throw new IllegalArgumentException(DUPLICATE_PHOTO_IDS_MESSAGE);
                }
            }
        }
    }
}
