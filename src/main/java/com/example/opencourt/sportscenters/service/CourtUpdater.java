package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.service.exception.CourtNotFoundException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class CourtUpdater {

    private final PhotoUpdater photoUpdater;

    public CourtUpdater(PhotoUpdater photoUpdater) {
        this.photoUpdater = photoUpdater;
    }

    public Court update(
            UpdateCourtRequest request,
            Map<UUID, Court> currentCourtsById,
            Map<UUID, PreparedPhotoMetadata> metadataByTempId
    ) {
        Court currentCourt = currentCourtsById.get(request.getId());
        if (currentCourt == null) {
            throw new CourtNotFoundException(request.getId());
        }

        List<Photo> photos = updatePhotos(request, currentCourt, metadataByTempId);
        return new Court(
                currentCourt.id(),
                updatedValue(request.getName(), currentCourt.name()),
                updatedValue(request.getPosition(), currentCourt.position()),
                updatedValue(request.getType(), currentCourt.type()),
                updatedValue(request.getConfiguration(), currentCourt.configuration()),
                updatedValue(request.getMaterial(), currentCourt.material()),
                updatedValue(request.getLighting(), currentCourt.lighting()),
                updatedValue(request.getHeight(), currentCourt.height()),
                updatedValue(request.getMarking(), currentCourt.marking()),
                photos
        );
    }

    private List<Photo> updatePhotos(
            UpdateCourtRequest request,
            Court currentCourt,
            Map<UUID, PreparedPhotoMetadata> metadataByTempId
    ) {
        if (request.getPhotos().isEmpty()) {
            return currentCourt.photos();
        }

        Map<UUID, Photo> currentPhotosById = new HashMap<>();
        for (Photo photo : currentCourt.photos()) {
            currentPhotosById.put(photo.id(), photo);
        }

        List<Photo> updatedPhotos = new ArrayList<>();
        for (PatchPhotoRequest photoRequest : request.getPhotos().getValue()) {
            updatedPhotos.add(photoUpdater.update(photoRequest, currentPhotosById, metadataByTempId));
        }
        return updatedPhotos;
    }

    private static <T> T updatedValue(PatchField<T> field, T currentValue) {
        return field.isPresent() ? field.getValue() : currentValue;
    }
}
