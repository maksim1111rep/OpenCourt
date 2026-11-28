package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class SportsCenterApplier {
    private final SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer;
    private final SportsCenterRepository sportsCenterRepository;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;
    private final EntityManager entityManager;
    private final SportsCenterMapper sportsCenterMapper;
    private final AppUserRepository appUserRepository;

    public SportsCenterApplier(SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer,
                               SportsCenterRepository sportsCenterRepository,
                               PendingImageDeletionRepository pendingImageDeletionRepository,
                               EntityManager entityManager, SportsCenterMapper sportsCenterMapper,
                               AppUserRepository appUserRepository) {
        this.sportsCenterEntitySynchronizer = sportsCenterEntitySynchronizer;
        this.sportsCenterRepository = sportsCenterRepository;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
        this.entityManager = entityManager;
        this.sportsCenterMapper = sportsCenterMapper;
        this.appUserRepository = appUserRepository;
    }

    @Transactional
    public SportsCenterApplyResult apply(UUID sportsCenterId, SportsCenter plannedSportsCenter, Long userId) {
        AppUserEntity user = appUserRepository.findByIdForShare(userId)
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        SportsCenterEntity sportsCenterEntity = sportsCenterRepository.findByIdForUpdate(sportsCenterId)
                .orElseThrow(SportsCenterVersionConflictException::new);
        Set<UserRole> roles = user.getRoles();
        boolean isOwner = userId.equals(sportsCenterEntity.getOwnerId())
                && (roles.contains(UserRole.CENTER_CREATOR) || roles.contains(UserRole.CENTER_ADMIN));
        boolean isAssignedAdmin = roles.contains(UserRole.CENTER_ADMIN)
                && sportsCenterEntity.getAdminIds().contains(userId);
        if (!roles.contains(UserRole.HEAD_ADMIN) && !isOwner && !isAssignedAdmin) {
            throw new AccessDeniedException("User is not an owner or an assigned administrator of the sports center");
        }
        if (!sportsCenterEntity.getVersion().equals(plannedSportsCenter.version())) {
            throw new SportsCenterVersionConflictException();
        }

        entityManager.lock(sportsCenterEntity, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        deferSynchronizationConstraints();
        List<String> imageKeys = sportsCenterEntitySynchronizer.synchronize(sportsCenterEntity, plannedSportsCenter);
        for (String imageKey : imageKeys) {
            pendingImageDeletionRepository.save(new PendingImageDeletionEntity(imageKey));
        }
        entityManager.flush();
        SportsCenter savedSportsCenter = sportsCenterMapper.toModel(sportsCenterEntity);
        return new SportsCenterApplyResult(savedSportsCenter, imageKeys);
    }

    private void deferSynchronizationConstraints() {
        entityManager.createNativeQuery("""
                SET CONSTRAINTS unique_sports_center_id_and_court_position,
                    unique_court_id_and_position,
                    unique_sports_center_id_and_day_of_week
                DEFERRED
                """).executeUpdate();
    }
}
