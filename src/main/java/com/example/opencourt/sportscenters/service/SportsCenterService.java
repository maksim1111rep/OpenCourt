package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.CreateSportsCenterUploadValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class SportsCenterService {

    private static final Map<String, String> EXTENSION_BY_IMAGE_TYPE = Map.of(
            "image/png", "png",
            "image/jpeg", "jpeg",
            "image/webp", "webp"
    );

    private final SportsCenterMapper sportsCenterMapper;
    private final CreateSportsCenterUploadValidator uploadValidator;
    private final UniqueDayOfWeekValidator uniqueDayOfWeekValidator;
    private final SportsCenterRepository sportsCenterRepository;

    @Autowired
    public SportsCenterService(
            SportsCenterMapper sportsCenterMapper, CreateSportsCenterUploadValidator uploadValidator,
            UniqueDayOfWeekValidator uniqueDayOfWeekValidator, SportsCenterRepository sportsCenterRepository) {
        this.sportsCenterMapper = sportsCenterMapper;
        this.uploadValidator = uploadValidator;
        this.uniqueDayOfWeekValidator = uniqueDayOfWeekValidator;
        this.sportsCenterRepository = sportsCenterRepository;
    }

    public SportsCenter create(CreateSportsCenterRequest request, MultiValueMap<String, MultipartFile> filesString) throws IOException {
        uploadValidator.checkValidTemporaryIds(request, filesString);

        uniqueDayOfWeekValidator.validate(request.weekSchedule());

        Map<UUID, MultipartFile> files = new HashMap<>();
        for (String tempId : filesString.keySet()) {
            files.put(UUID.fromString(tempId), filesString.get(tempId).getFirst());
        }
        Map<CreatePhotoRequest, PreparedPhotoMetadata> preparedMetadataByPhotoRequest = new HashMap<>();
        for (CreateCourtRequest courtRequest : request.courts()) {
            for (CreatePhotoRequest photoRequest : courtRequest.photos()) {
                MultipartFile file = files.get(photoRequest.tempId());
                preparedMetadataByPhotoRequest.put(photoRequest, preparePhotoMetadata(file));
            }
        }
        SportsCenter sportsCenter = sportsCenterMapper.toModel(request, preparedMetadataByPhotoRequest);

        SportsCenterEntity sportsCenterEntity = sportsCenterMapper.toEntity(sportsCenter);
        sportsCenterRepository.save(sportsCenterEntity);

        return sportsCenterMapper.toModel(sportsCenterEntity);
    }

    private PreparedPhotoMetadata preparePhotoMetadata(MultipartFile file) throws IOException {
        String mimeType = file.getContentType();
        if (EXTENSION_BY_IMAGE_TYPE.get(mimeType) == null) {
            throw new IllegalArgumentException(String.format("Invalid stated mime type for file: %s", mimeType));
        }
        String name = String.format("%s.%s", UUID.randomUUID().toString(), EXTENSION_BY_IMAGE_TYPE.get(mimeType));
        Long sizeBytes = file.getSize();
        return new PreparedPhotoMetadata(name, mimeType, sizeBytes);
    }
}
