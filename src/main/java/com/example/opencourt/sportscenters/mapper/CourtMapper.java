package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class CourtMapper {
    private final PhotoMapper photoMapper;

    @Autowired
    public CourtMapper(PhotoMapper photoMapper) {
        this.photoMapper = photoMapper;
    }

    public Court toModel(CreateCourtRequest courtRequest,
                         Map<UUID, PreparedPhotoMetadata> metadataByTempId) {
        List<Photo> photos = new ArrayList<>();
        for (CreatePhotoRequest photoRequest : courtRequest.photos()) {
            PreparedPhotoMetadata metadata = metadataByTempId.get(photoRequest.tempId());
            if (metadata == null) {
                throw new IllegalStateException(
                        "Prepared photo metadata not found for temporary ID: " + photoRequest.tempId());
            }
            photos.add(photoMapper.toModel(photoRequest, metadata));
        }
        return new Court(null, courtRequest.name(), courtRequest.position(), courtRequest.type(),
                courtRequest.configuration(), courtRequest.material(), courtRequest.lighting(), courtRequest.height(),
                courtRequest.marking(), photos);
    }

    public CourtEntity toEntity(Court court, SportsCenterEntity sportsCenterEntity) {
        CourtEntity courtEntity = new CourtEntity(sportsCenterEntity, court.name(), court.position(), court.type(),
                court.configuration(), court.material(), court.lighting(), court.height(), court.marking());
        for (Photo photo : court.photos()) {
            PhotoEntity photoEntity = photoMapper.toEntity(photo, courtEntity);
            courtEntity.addPhoto(photoEntity);
        }
        return courtEntity;
    }

    public Court toModel(CourtEntity courtEntity) {
        List<Photo> photos = new ArrayList<>();
        for (PhotoEntity photoEntity : courtEntity.getPhotos()) {
            photos.add(photoMapper.toModel(photoEntity));
        }
        return new Court(courtEntity.getId(), courtEntity.getName(), courtEntity.getPosition(),
                courtEntity.getCourtType(), courtEntity.getCourtConfiguration(), courtEntity.getCourtMaterial(),
                courtEntity.getCourtLighting(), courtEntity.getCourtHoopHeightCm(), courtEntity.getCourtMarking(),
                photos);
    }
}
