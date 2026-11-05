package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.PhotoUploadRequestValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

@Service
public class SportsCenterService {

    private static final Logger logger = LoggerFactory.getLogger(SportsCenterService.class);

    private static final Map<String, String> EXTENSION_BY_IMAGE_TYPE = Map.of("image/png", "png",
            "image/jpeg", "jpeg", "image/webp", "webp");

    private final SportsCenterMapper sportsCenterMapper;
    private final PhotoUploadRequestValidator uploadValidator;
    private final UniqueDayOfWeekValidator uniqueDayOfWeekValidator;
    private final PhotoUploadCoordinator photoUploadCoordinator;
    private final ImageService imageService;
    private final SportsCenterRepository sportsCenterRepository;
    private final SportsCenterDeletionTransaction sportsCenterDeletionTransaction;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;

    @Autowired
    public SportsCenterService(SportsCenterMapper sportsCenterMapper, PhotoUploadRequestValidator uploadValidator,
                               UniqueDayOfWeekValidator uniqueDayOfWeekValidator,
                               PhotoUploadCoordinator photoUploadCoordinator, ImageService imageService,
                               SportsCenterRepository sportsCenterRepository,
                               SportsCenterDeletionTransaction sportsCenterDeletionTransaction,
                               PendingImageDeletionRepository pendingImageDeletionRepository) {
        this.sportsCenterMapper = sportsCenterMapper;
        this.uploadValidator = uploadValidator;
        this.uniqueDayOfWeekValidator = uniqueDayOfWeekValidator;
        this.photoUploadCoordinator = photoUploadCoordinator;
        this.imageService = imageService;
        this.sportsCenterRepository = sportsCenterRepository;
        this.sportsCenterDeletionTransaction = sportsCenterDeletionTransaction;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
    }

    public SportsCenter create(CreateSportsCenterRequest request, MultiValueMap<String, MultipartFile> filesString)
            throws IOException {
        uploadValidator.validate(request, filesString);

        uniqueDayOfWeekValidator.validate(request);

        Map<UUID, MultipartFile> files = new HashMap<>();
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = new HashMap<>();
        for (String key : filesString.keySet()) {
            UUID tempId = UUID.fromString(key);
            MultipartFile file = filesString.get(key).getFirst();
            files.put(tempId, file);
            metadataByTempId.put(tempId, preparePhotoMetadata(file));
        }
        SportsCenter sportsCenter = sportsCenterMapper.toModel(request, metadataByTempId);
        SportsCenter returnedSportsCenter = null;

        List<String> attemptedImageKeys = photoUploadCoordinator.upload(files, metadataByTempId);
        try {
            SportsCenterEntity sportsCenterEntity = sportsCenterMapper.toEntity(sportsCenter);
            sportsCenterRepository.save(sportsCenterEntity);

            returnedSportsCenter = sportsCenterMapper.toModel(sportsCenterEntity);
        } catch (Exception originalException) {
            photoUploadCoordinator.compensate(attemptedImageKeys, originalException);
            throw originalException;
        }
        photoUploadCoordinator.complete(attemptedImageKeys);
        return returnedSportsCenter;
    }

    @Transactional(readOnly = true)
    public Optional<SportsCenter> get(UUID sportsCenterId) {
        Optional<SportsCenterEntity> optionalSportsCenterEntity = sportsCenterRepository.findById(sportsCenterId);
        if (optionalSportsCenterEntity.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(sportsCenterMapper.toModel(optionalSportsCenterEntity.get()));
    }

    public void delete(UUID sportsCenterId, Long expectedVersion) {
        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion);
        for (String imageKey : imageKeys) {
            try {
                imageService.delete(imageKey);
                pendingImageDeletionRepository.deleteByImageKey(imageKey);
            } catch (Exception e) {
                logger.warn("Could not complete image deletion for key {}", imageKey, e);
            }
        }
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
