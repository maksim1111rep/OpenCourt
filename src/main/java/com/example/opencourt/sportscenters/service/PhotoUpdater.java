package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.service.exception.PhotoNotFoundException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class PhotoUpdater {

    public Photo update(
            PatchPhotoRequest request,
            Map<UUID, Photo> currentPhotosById,
            Map<UUID, PreparedPhotoMetadata> metadataByTempId
    ) {
        if (request.getId().isPresent()) {
            UUID photoId = request.getId().getValue();
            Photo currentPhoto = currentPhotosById.get(photoId);
            if (currentPhoto == null) {
                throw new PhotoNotFoundException(photoId);
            }
            return new Photo(
                    currentPhoto.id(),
                    currentPhoto.name(),
                    currentPhoto.mimeType(),
                    currentPhoto.sizeBytes(),
                    request.getPosition()
            );
        }

        UUID tempId = request.getTempId().getValue();
        PreparedPhotoMetadata metadata = metadataByTempId.get(tempId);
        if (metadata == null) {
            throw new IllegalStateException(
                    "Prepared photo metadata not found for temporary ID: " + tempId);
        }
        return new Photo(
                null,
                metadata.name(),
                metadata.mimeType(),
                metadata.sizeBytes(),
                request.getPosition()
        );
    }
}
