package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.upload.PhotoUpload;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.CreateSportsCenterUploadValidator;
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

    private static final Map<String, String> EXTENSION_BY_IMAGE_TYPE = Map.of(
            "image/png", "png",
            "image/jpeg", "jpeg",
            "image/webp", "webp"
    );

    private final SportsCenterMapper sportsCenterMapper;
    private final CreateSportsCenterUploadValidator uploadValidator;
    private final UniqueDayOfWeekValidator uniqueDayOfWeekValidator;
    private final ImageService imageService;
    private final SportsCenterRepository sportsCenterRepository;
    private final SportsCenterDeletionTransaction sportsCenterDeletionTransaction;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;
    private final PendingImageUploadRepository pendingImageUploadRepository;

    @Autowired
    public SportsCenterService(
            SportsCenterMapper sportsCenterMapper, CreateSportsCenterUploadValidator uploadValidator,
            UniqueDayOfWeekValidator uniqueDayOfWeekValidator, ImageService imageService,
            SportsCenterRepository sportsCenterRepository, SportsCenterDeletionTransaction sportsCenterDeletionTransaction,
            PendingImageDeletionRepository pendingImageDeletionRepository,
            PendingImageUploadRepository pendingImageUploadRepository) {
        this.sportsCenterMapper = sportsCenterMapper;
        this.uploadValidator = uploadValidator;
        this.uniqueDayOfWeekValidator = uniqueDayOfWeekValidator;
        this.imageService = imageService;
        this.sportsCenterRepository = sportsCenterRepository;
        this.sportsCenterDeletionTransaction = sportsCenterDeletionTransaction;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
        this.pendingImageUploadRepository = pendingImageUploadRepository;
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
        SportsCenter returnedSportsCenter = null;

        List<String> attemptedImageKeys = new ArrayList<>();
        try {
            for (Map.Entry<CreatePhotoRequest, PreparedPhotoMetadata> entry : preparedMetadataByPhotoRequest.entrySet()) {
                CreatePhotoRequest photoRequest = entry.getKey();
                PreparedPhotoMetadata photoMetadata = entry.getValue();
                MultipartFile file = files.get(photoRequest.tempId());
                PhotoUpload photoUpload = preparePhotoUpload(file, photoMetadata);
                attemptedImageKeys.add(photoUpload.name());
                pendingImageUploadRepository.save(new PendingImageUploadEntity(photoUpload.name()));
                imageService.upload(photoUpload);
            }

            SportsCenterEntity sportsCenterEntity = sportsCenterMapper.toEntity(sportsCenter);
            sportsCenterRepository.save(sportsCenterEntity);

            returnedSportsCenter = sportsCenterMapper.toModel(sportsCenterEntity);
        } catch (Exception originalException) {
            compensateImageUploads(attemptedImageKeys, originalException);
            throw originalException;
        }
        for (String imageKey : attemptedImageKeys) {
            try {
                pendingImageUploadRepository.deleteByLoadingImageKey(imageKey);
            } catch (Exception e) {
                logger.warn("Could not delete pending image key {}", imageKey, e);
            }
        }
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

    private PhotoUpload preparePhotoUpload(MultipartFile file, PreparedPhotoMetadata preparedPhotoMetadata) throws IOException {
        return new PhotoUpload(preparedPhotoMetadata.name(), preparedPhotoMetadata.mimeType(), file.getBytes());
    }

    private void compensateImageUploads(List<String> attemptedImageKeys, Exception originalException) {
        for (String imageKey : attemptedImageKeys) {
            try {
                imageService.delete(imageKey);
                pendingImageUploadRepository.deleteByLoadingImageKey(imageKey);
            } catch (RuntimeException e) {
                originalException.addSuppressed(e);
            }
        }
    }
}
