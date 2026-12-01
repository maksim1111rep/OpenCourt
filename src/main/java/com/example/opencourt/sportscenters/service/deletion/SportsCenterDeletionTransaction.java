package com.example.opencourt.sportscenters.service.deletion;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.CourtRepository;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.deletion.access.SportsCenterDeletionAccessRule;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SportsCenterDeletionTransaction {

    private final SportsCenterRepository sportsCenterRepository;
    private final CourtRepository courtRepository;
    private final PhotoRepository photoRepository;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;
    private final AppUserRepository appUserRepository;
    private final List<SportsCenterDeletionAccessRule> accessRules;

    public SportsCenterDeletionTransaction(SportsCenterRepository sportsCenterRepository,
                                          CourtRepository courtRepository, PhotoRepository photoRepository,
                                          PendingImageDeletionRepository pendingImageDeletionRepository,
                                          AppUserRepository appUserRepository,
                                          List<SportsCenterDeletionAccessRule> accessRules) {
        this.sportsCenterRepository = sportsCenterRepository;
        this.courtRepository = courtRepository;
        this.photoRepository = photoRepository;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
        this.appUserRepository = appUserRepository;
        this.accessRules = accessRules;
    }

    @Transactional
    public List<String> delete(UUID sportsCenterId, Long expectedVersion, Long userId) {
        AppUserEntity user = appUserRepository.findByIdForShare(userId)
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        Optional<SportsCenterEntity> sportsCenter = sportsCenterRepository.findByIdForUpdate(sportsCenterId);
        if (sportsCenter.isEmpty()) {
            return List.of();
        }
        if (accessRules.stream().noneMatch(rule -> rule.allows(user, sportsCenter.get()))) {
            throw new AccessDeniedException("User does not have permission to delete the sports center");
        }
        if (expectedVersion == null) {
            throw new SportsCenterVersionRequiredException();
        }
        if (!expectedVersion.equals(sportsCenter.get().getVersion())) {
            throw new SportsCenterVersionConflictException();
        }

        List<String> imageKeys = new ArrayList<>();
        List<UUID> courtIds = courtRepository.findIdBySportsCenterId(sportsCenterId);
        for (UUID courtId : courtIds) {
            imageKeys.addAll(photoRepository.findNameByCourtId(courtId));
        }

        for (String imageKey : imageKeys) {
            pendingImageDeletionRepository.save(new PendingImageDeletionEntity(imageKey));
        }

        sportsCenterRepository.delete(sportsCenter.get());
        return imageKeys;
    }
}
