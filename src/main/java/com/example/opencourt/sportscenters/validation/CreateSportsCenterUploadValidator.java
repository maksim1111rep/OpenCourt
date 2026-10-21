package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashSet;
import java.util.UUID;

@Component
public class CreateSportsCenterUploadValidator {
    public void checkValidTemporaryIds(CreateSportsCenterRequest request, MultiValueMap<String, MultipartFile> files) {
        HashSet<UUID> temporaryIds = new HashSet<>();
        for (CreateCourtRequest courtRequest : request.courts()) {
            for (CreatePhotoRequest photoRequest : courtRequest.photos()) {
                if (temporaryIds.contains(photoRequest.tempId())) {
                    throw new IllegalArgumentException("Temporary IDs must be unique in metadata");
                }
                temporaryIds.add(photoRequest.tempId());
            }
        }
        HashSet<UUID> filesIds = new HashSet<>();
        for (String key : files.keySet()) {
            UUID uuid = UUID.fromString(key);
            if (filesIds.contains(uuid)) {
                throw new IllegalArgumentException("Temporary IDs in files must be unique");
            }
            filesIds.add(uuid);
            if (files.get(key).size() != 1) {
                throw new IllegalArgumentException("Temporary ID must have exactly 1 file");
            }
        }
        if (!filesIds.equals(temporaryIds)) {
            throw new IllegalArgumentException("Files must contain all and only temporary IDs from metadata");
        }
    }
}
