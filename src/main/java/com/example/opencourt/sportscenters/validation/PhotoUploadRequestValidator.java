package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class PhotoUploadRequestValidator {

    public void validate(
            CreateSportsCenterRequest request,
            MultiValueMap<String, MultipartFile> files
    ) {
        List<UUID> temporaryIds = new ArrayList<>();
        for (CreateCourtRequest courtRequest : request.courts()) {
            for (CreatePhotoRequest photoRequest : courtRequest.photos()) {
                temporaryIds.add(photoRequest.tempId());
            }
        }
        validateTemporaryIds(temporaryIds, files);
    }

    public void validate(
            PatchSportsCenterRequest request,
            MultiValueMap<String, MultipartFile> files
    ) {
        List<UUID> temporaryIds = new ArrayList<>();
        PatchField<PatchCourtsRequest> courts = request.getCourts();
        if (courts.isPresent()) {
            PatchCourtsRequest courtsRequest = courts.getValue();
            for (CreateCourtRequest courtRequest : courtsRequest.getCreate()) {
                for (CreatePhotoRequest photoRequest : courtRequest.photos()) {
                    temporaryIds.add(photoRequest.tempId());
                }
            }
            for (UpdateCourtRequest courtRequest : courtsRequest.getUpdate()) {
                PatchField<List<PatchPhotoRequest>> photos = courtRequest.getPhotos();
                if (photos.isPresent()) {
                    for (PatchPhotoRequest photoRequest : photos.getValue()) {
                        PatchField<UUID> temporaryId = photoRequest.getTempId();
                        if (temporaryId.isPresent()) {
                            temporaryIds.add(temporaryId.getValue());
                        }
                    }
                }
            }
        }
        validateTemporaryIds(temporaryIds, files);
    }

    private void validateTemporaryIds(
            List<UUID> temporaryIds,
            MultiValueMap<String, MultipartFile> files
    ) {
        Set<UUID> uniqueTemporaryIds = new HashSet<>();
        for (UUID temporaryId : temporaryIds) {
            if (!uniqueTemporaryIds.add(temporaryId)) {
                throw new IllegalArgumentException("Temporary IDs must be unique in metadata");
            }
        }

        Set<UUID> fileIds = new HashSet<>();
        for (String key : files.keySet()) {
            UUID fileId = UUID.fromString(key);
            if (!fileIds.add(fileId)) {
                throw new IllegalArgumentException("Temporary IDs in files must be unique");
            }
            if (files.get(key).size() != 1) {
                throw new IllegalArgumentException("Temporary ID must have exactly 1 file");
            }
        }
        if (!fileIds.equals(uniqueTemporaryIds)) {
            throw new IllegalArgumentException("Files must contain all and only temporary IDs from metadata");
        }
    }
}
