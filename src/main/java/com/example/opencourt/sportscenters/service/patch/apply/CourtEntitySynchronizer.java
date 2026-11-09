package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.mapper.PhotoMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class CourtEntitySynchronizer {

    private final PhotoMapper photoMapper;

    public CourtEntitySynchronizer(PhotoMapper photoMapper) {
        this.photoMapper = photoMapper;
    }

    public List<String> synchronize(CourtEntity currentEntity, Court plannedCourt) {
        if (plannedCourt.id() == null || !plannedCourt.id().equals(currentEntity.getId())) {
            throw new IllegalStateException("Planned court ID must match the current court ID");
        }
        Map<UUID, PhotoEntity> currentPhotosById = new HashMap<>();
        for (PhotoEntity currentPhoto : currentEntity.getPhotos()) {
            currentPhotosById.put(currentPhoto.getId(), currentPhoto);
        }
        for (Photo plannedPhoto : plannedCourt.photos()) {
            if (plannedPhoto.id() != null) {
                validateExistingPhoto(plannedPhoto, currentPhotosById.get(plannedPhoto.id()));
            }
        }

        updateFields(currentEntity, plannedCourt);

        Set<UUID> retainedPhotoIds = new HashSet<>();
        for (Photo plannedPhoto : plannedCourt.photos()) {
            if (plannedPhoto.id() == null) {
                currentEntity.addPhoto(photoMapper.toEntity(plannedPhoto, currentEntity));
            } else {
                PhotoEntity currentPhoto = currentPhotosById.get(plannedPhoto.id());
                currentPhoto.setPosition(plannedPhoto.position());
                retainedPhotoIds.add(plannedPhoto.id());
            }
        }

        List<String> imageKeysToDelete = new ArrayList<>();
        for (PhotoEntity currentPhoto : currentPhotosById.values()) {
            if (!retainedPhotoIds.contains(currentPhoto.getId())) {
                imageKeysToDelete.add(currentPhoto.getName());
                currentEntity.removePhoto(currentPhoto);
            }
        }
        return imageKeysToDelete;
    }

    private void updateFields(CourtEntity currentEntity, Court plannedCourt) {
        currentEntity.setName(plannedCourt.name());
        currentEntity.setPosition(plannedCourt.position());
        currentEntity.setCourtType(plannedCourt.type());
        currentEntity.setCourtConfiguration(plannedCourt.configuration());
        currentEntity.setCourtMaterial(plannedCourt.material());
        currentEntity.setCourtLighting(plannedCourt.lighting());
        currentEntity.setCourtHoopHeightCm(plannedCourt.height());
        currentEntity.setCourtMarking(plannedCourt.marking());
    }

    private void validateExistingPhoto(Photo plannedPhoto, PhotoEntity currentPhoto) {
        if (currentPhoto == null) {
            throw new IllegalStateException("Planned photo does not belong to the current court: " + plannedPhoto.id());
        }
        if (!plannedPhoto.name().equals(currentPhoto.getName())
                || !plannedPhoto.mimeType().equals(currentPhoto.getMimeType())
                || !plannedPhoto.sizeBytes().equals(currentPhoto.getSizeBytes())) {
            throw new IllegalStateException("Existing photo metadata must not change: " + plannedPhoto.id());
        }
    }
}
