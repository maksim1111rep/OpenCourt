package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.courts.model.Court;
import com.example.opencourt.sportscenters.courts.model.Photo;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class CourtMapper {
    private final PhotoMapper photoMapper;

    @Autowired
    public CourtMapper(PhotoMapper photoMapper) {
        this.photoMapper = photoMapper;
    }

    public Court toModel(
            CreateCourtRequest courtRequest, Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest) {
        List<Photo> photos = new ArrayList<>();
        for (CreatePhotoRequest photoRequest : courtRequest.photos()) {
            photos.add(photoMapper.toModel(photoRequest, preparedUploadByPhotoRequest.get(photoRequest)));
        }
        return new Court(null, courtRequest.name(), courtRequest.position(), courtRequest.type(),
                courtRequest.configuration(), courtRequest.material(), courtRequest.lighting(), courtRequest.height(),
                courtRequest.marking(), photos);
    }
}
