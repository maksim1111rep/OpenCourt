package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.courts.model.Photo;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.springframework.stereotype.Component;

@Component
public class PhotoMapper {
    public Photo toModel(CreatePhotoRequest photoRequest, PreparedPhotoUpload photoUpload) {
        return new Photo(
                null, photoUpload.name(), photoUpload.mimeType(), photoUpload.sizeBytes(), photoRequest.position());
    }
}
