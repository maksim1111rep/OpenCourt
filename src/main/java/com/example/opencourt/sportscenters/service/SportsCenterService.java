package com.example.opencourt.sportscenters.service;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.service.CityService;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.admins.query.SportsCenterAdminsReader;
import com.example.opencourt.sportscenters.service.admins.query.access.SportsCenterAdminsReadAccessRule;
import com.example.opencourt.sportscenters.service.admins.removal.access.SportsCenterAdminsRemovalAccessRule;
import com.example.opencourt.sportscenters.service.assignment.SportsCenterAdminAssignmentValidator;
import com.example.opencourt.sportscenters.service.assignment.access.SportsCenterAdminAssignmentAccessRule;
import com.example.opencourt.sportscenters.service.creation.SportsCenterCreationTransaction;
import com.example.opencourt.sportscenters.service.deletion.SportsCenterDeletionTransaction;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.sportscenters.service.patch.access.SportsCenterPatchAccessPrecheck;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplyResult;
import com.example.opencourt.sportscenters.service.patch.plan.SportsCenterPlanner;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.PhotoUploadRequestValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import com.example.opencourt.sportscenters.validation.UniquePatchRequestIdentifiersValidator;
import com.example.opencourt.user.locking.AppUserLocker;
import com.example.opencourt.user.model.LockedPair;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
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
    private final CityService cityService;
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
    private final AppUserRepository appUserRepository;
    private final List<SportsCenterAdminAssignmentAccessRule> assignmentAccessRules;
    private final SportsCenterAdminAssignmentValidator assignmentValidator;
    private final SportsCenterAdminsReader sportsCenterAdminsReader;
    private final List<SportsCenterAdminsReadAccessRule> adminsReadAccessRules;
    private final AppUserLocker appUserLocker;
    private final List<SportsCenterAdminsRemovalAccessRule> adminsRemovalAccessRules;

    @Autowired
    public SportsCenterService(SportsCenterMapper sportsCenterMapper, PhotoUploadRequestValidator uploadValidator,
                               CityService cityService, UniqueDayOfWeekValidator uniqueDayOfWeekValidator,
                               UniquePatchRequestIdentifiersValidator uniquePatchRequestIdentifiersValidator,
                               SportsCenterPlanner sportsCenterPlanner, SportsCenterApplier sportsCenterApplier,
                               PhotoCoordinator photoCoordinator, SportsCenterRepository sportsCenterRepository,
                               SportsCenterDeletionTransaction sportsCenterDeletionTransaction,
                               SportsCenterCreationTransaction sportsCenterCreationTransaction,
                               SportsCenterPatchAccessPrecheck sportsCenterPatchAccessPrecheck,
                               AppUserRepository appUserRepository,
                               List<SportsCenterAdminAssignmentAccessRule> assignmentAccessRules,
                               SportsCenterAdminAssignmentValidator assignmentValidator,
                               SportsCenterAdminsReader sportsCenterAdminsReader,
                               List<SportsCenterAdminsReadAccessRule> adminsReadAccessRules,
                               AppUserLocker appUserLocker,
                               List<SportsCenterAdminsRemovalAccessRule> adminsRemovalAccessRules) {
        this.sportsCenterMapper = sportsCenterMapper;
        this.cityService = cityService;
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
        this.appUserRepository = appUserRepository;
        this.assignmentAccessRules = assignmentAccessRules;
        this.assignmentValidator = assignmentValidator;
        this.sportsCenterAdminsReader = sportsCenterAdminsReader;
        this.adminsReadAccessRules = adminsReadAccessRules;
        this.appUserLocker = appUserLocker;
        this.adminsRemovalAccessRules = adminsRemovalAccessRules;
    }

    public SportsCenter create(CreateSportsCenterRequest request, MultiValueMap<String, MultipartFile> filesString,
                               Long ownerId)
            throws IOException {
        uploadValidator.validate(request, filesString);

        uniqueDayOfWeekValidator.validate(request);
        City city = cityService.get(request.cityId());

        Map<UUID, MultipartFile> files = new HashMap<>();
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = new HashMap<>();
        for (String key : filesString.keySet()) {
            UUID tempId = UUID.fromString(key);
            MultipartFile file = filesString.get(key).getFirst();
            files.put(tempId, file);
            metadataByTempId.put(tempId, preparePhotoMetadata(file));
        }
        SportsCenter sportsCenter = sportsCenterMapper.toModel(request, city, metadataByTempId, ownerId);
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

    @Transactional
    public Optional<SportsCenter> get(UUID sportsCenterId) {
        Optional<SportsCenterEntity> approvedCenter =
                sportsCenterRepository.findByIdAndApprovedTrueForShare(sportsCenterId);
        if (approvedCenter.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(sportsCenterMapper.toModel(approvedCenter.get()));
    }

    @Transactional
    public SportsCenterAdminsResponse getAdmins(UUID sportsCenterId, Integer pageNumber, Integer pageSize,
                                               Long requestingUserId) {
        AppUserEntity requestingUser = appUserRepository.findByIdForShare(requestingUserId)
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        SportsCenterEntity sportsCenter = sportsCenterRepository.findByIdForShare(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));
        if (adminsReadAccessRules.stream().noneMatch(rule -> rule.allows(requestingUser, sportsCenter))) {
            throw new AccessDeniedException("User does not have permission to view sports center administrators");
        }

        Long version = sportsCenter.getVersion();
        Page<AppUserResponse> admins = sportsCenterAdminsReader.read(pageNumber, pageSize, sportsCenterId);
        return new SportsCenterAdminsResponse(version, admins);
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

    @Transactional
    public void assignAdmin(UUID sportsCenterId, Long assignedUserId, Long expectedVersion, Long requestingUserId) {
        LockedPair lockedPair = appUserLocker.lockPairForNoKeyUpdate(requestingUserId, assignedUserId);
        Optional<AppUserEntity> optionalRequestingUser = lockedPair.requestingUser();
        Optional<AppUserEntity> optionalAssignedUser = lockedPair.targetUser();
        AppUserEntity requestingUser = optionalRequestingUser
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        SportsCenterEntity sportsCenter = sportsCenterRepository.findByIdForUpdate(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));

        if (assignmentAccessRules.stream().noneMatch(rule -> rule.allows(requestingUser, sportsCenter))) {
            throw new AccessDeniedException("User does not have permission to assign a sports center administrator");
        }
        if (expectedVersion == null) {
            throw new SportsCenterVersionRequiredException();
        }
        if (!expectedVersion.equals(sportsCenter.getVersion())) {
            throw new SportsCenterVersionConflictException();
        }

        AppUserEntity assignedUser = optionalAssignedUser.orElseThrow(() -> new UserNotFoundException(assignedUserId));
        assignmentValidator.validate(assignedUser, sportsCenter);
        assignedUser.addRole(UserRole.CENTER_ADMIN);
        sportsCenter.addAdmin(assignedUserId);
    }

    @Transactional
    public void removeAdmin(UUID sportsCenterId, Long targetUserId, Long expectedVersion, Long requestingUserId) {
        LockedPair lockedPair = appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId);
        Optional<AppUserEntity> optionalRequestingUser = lockedPair.requestingUser();
        Optional<AppUserEntity> optionalTargetUser = lockedPair.targetUser();
        AppUserEntity requestingUser = optionalRequestingUser
                .orElseThrow(() -> new AccessDeniedException("User was not found"));

        SportsCenterEntity sportsCenter = sportsCenterRepository.findByIdForNoKeyUpdate(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));

        if (adminsRemovalAccessRules.stream().noneMatch(rule -> rule.allows(requestingUser, sportsCenter))) {
            throw new AccessDeniedException("User does not have permission to remove a sports center administrator");
        }
        if (expectedVersion == null) {
            throw new SportsCenterVersionRequiredException();
        }
        if (!expectedVersion.equals(sportsCenter.getVersion())) {
            throw new SportsCenterVersionConflictException();
        }

        AppUserEntity targetUser = optionalTargetUser.orElseThrow(() -> new UserNotFoundException(targetUserId));
        sportsCenter.removeAdmin(targetUserId);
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
