package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.creation.SportsCenterCreationTransaction;
import com.example.opencourt.sportscenters.service.deletion.SportsCenterDeletionTransaction;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.patch.access.SportsCenterPatchAccessPrecheck;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplyResult;
import com.example.opencourt.sportscenters.service.patch.plan.SportsCenterPlanner;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.PhotoUploadRequestValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import com.example.opencourt.sportscenters.validation.UniquePatchRequestIdentifiersValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

@Service
public class SportsCenterService {

    private static final Map<String, String> EXTENSION_BY_IMAGE_TYPE = Map.of("image/png", "png",
            "image/jpeg", "jpeg", "image/webp", "webp");

    private final SportsCenterMapper sportsCenterMapper;
    private final PhotoUploadRequestValidator uploadValidator;
    private final UniqueDayOfWeekValidator uniqueDayOfWeekValidator;
    private final UniquePatchRequestIdentifiersValidator uniquePatchRequestIdentifiersValidator;
    private final SportsCenterPlanner sportsCenterPlanner;
    private final SportsCenterApplier sportsCenterApplier;
    private final PhotoCoordinator photoCoordinator;
    private final SportsCenterRepository sportsCenterRepository;
    private final SportsCenterDeletionTransaction sportsCenterDeletionTransaction;
    private final SportsCenterCreationTransaction sportsCenterCreationTransaction;
    private final SportsCenterPatchAccessPrecheck sportsCenterPatchAccessPrecheck;

    @Autowired
    public SportsCenterService(SportsCenterMapper sportsCenterMapper, PhotoUploadRequestValidator uploadValidator,
                               UniqueDayOfWeekValidator uniqueDayOfWeekValidator,
                               UniquePatchRequestIdentifiersValidator uniquePatchRequestIdentifiersValidator,
                               SportsCenterPlanner sportsCenterPlanner, SportsCenterApplier sportsCenterApplier,
                               PhotoCoordinator photoCoordinator, SportsCenterRepository sportsCenterRepository,
                               SportsCenterDeletionTransaction sportsCenterDeletionTransaction,
                               SportsCenterCreationTransaction sportsCenterCreationTransaction,
                               SportsCenterPatchAccessPrecheck sportsCenterPatchAccessPrecheck) {
        this.sportsCenterMapper = sportsCenterMapper;
        this.uploadValidator = uploadValidator;
        this.uniqueDayOfWeekValidator = uniqueDayOfWeekValidator;
        this.uniquePatchRequestIdentifiersValidator = uniquePatchRequestIdentifiersValidator;
        this.sportsCenterPlanner = sportsCenterPlanner;
        this.sportsCenterApplier = sportsCenterApplier;
        this.photoCoordinator = photoCoordinator;
        this.sportsCenterRepository = sportsCenterRepository;
        this.sportsCenterDeletionTransaction = sportsCenterDeletionTransaction;
        this.sportsCenterCreationTransaction = sportsCenterCreationTransaction;
        this.sportsCenterPatchAccessPrecheck = sportsCenterPatchAccessPrecheck;
    }

    public SportsCenter create(CreateSportsCenterRequest request, MultiValueMap<String, MultipartFile> filesString,
                               Long ownerId)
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
        SportsCenter sportsCenter = sportsCenterMapper.toModel(request, metadataByTempId, ownerId);
        SportsCenter returnedSportsCenter;

        List<String> attemptedImageKeys = photoCoordinator.upload(files, metadataByTempId);
        try {
            returnedSportsCenter = sportsCenterCreationTransaction.create(sportsCenter);
        } catch (Exception originalException) {
            photoCoordinator.compensate(attemptedImageKeys, originalException);
            throw originalException;
        }
        photoCoordinator.complete(attemptedImageKeys);
        return returnedSportsCenter;
    }

    @Transactional(readOnly = true)
    public Optional<SportsCenter> get(UUID sportsCenterId) {
        Optional<SportsCenterEntity> approvedCenter = sportsCenterRepository.findByIdAndApprovedTrue(sportsCenterId);
        if (approvedCenter.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(sportsCenterMapper.toModel(approvedCenter.get()));
    }

    @Transactional(readOnly = true)
    public Long getOwnerId(UUID sportsCenterId) {
        SportsCenterEntity sportsCenter = sportsCenterRepository.findById(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));
        return sportsCenter.getOwnerId();
    }

    @Transactional(readOnly = true)
    public boolean isAdmin(UUID sportsCenterId, Long userId) {
        SportsCenterEntity sportsCenter = sportsCenterRepository.findById(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));
        return sportsCenter.getAdminIds().contains(userId);
    }

    public SportsCenter patch(UUID sportsCenterId, PatchSportsCenterRequest request,
                              MultiValueMap<String, MultipartFile> filesString,
                              Long expectedVersion, Long userId) throws IOException {
        sportsCenterPatchAccessPrecheck.check(sportsCenterId, userId);
        uploadValidator.validate(request, filesString);
        uniqueDayOfWeekValidator.validate(request);
        uniquePatchRequestIdentifiersValidator.validate(request);

        Map<UUID, MultipartFile> files = new HashMap<>();
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = new HashMap<>();
        for (String key : filesString.keySet()) {
            UUID tempId = UUID.fromString(key);
            MultipartFile file = filesString.get(key).getFirst();
            files.put(tempId, file);
            metadataByTempId.put(tempId, preparePhotoMetadata(file));
        }

        SportsCenter plannedSportsCenter =
                sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion);

        List<String> attemptedImageKeys = photoCoordinator.upload(files, metadataByTempId);
        SportsCenterApplyResult applyResult;
        try {
            applyResult = sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, userId);
        } catch (Exception originalException) {
            photoCoordinator.compensate(attemptedImageKeys, originalException);
            throw originalException;
        }
        photoCoordinator.delete(applyResult.deletedImageKeys());
        photoCoordinator.complete(attemptedImageKeys);
        return applyResult.sportsCenter();
    }

    public void delete(UUID sportsCenterId, Long expectedVersion, Long userId) {
        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, userId);
        photoCoordinator.delete(imageKeys);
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
