package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.springframework.stereotype.Component;

@Component
public class PhotoMapper {
    public Photo toModel(CreatePhotoRequest photoRequest, PreparedPhotoUpload photoUpload) {
        return new Photo(
                null, photoUpload.name(), photoUpload.mimeType(), photoUpload.sizeBytes(), photoRequest.position());
    }

    public PhotoEntity toEntity(Photo photo, CourtEntity courtEntity) {
        return new PhotoEntity(courtEntity, photo.name(), photo.mimeType(), photo.sizeBytes(), photo.position());
    }

    public Photo toModel(PhotoEntity photoEntity) {
        return new Photo(photoEntity.getId(), photoEntity.getName(), photoEntity.getMimeType(),
                photoEntity.getSizeBytes(), photoEntity.getPosition());
    }
}
