package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SportsCenterApplier {
    private final SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer;
    private final SportsCenterRepository sportsCenterRepository;
    private final PendingImageDeletionRepository pendingImageDeletionRepository;
    private final EntityManager entityManager;

    public SportsCenterApplier(SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer,
                               SportsCenterRepository sportsCenterRepository,
                               PendingImageDeletionRepository pendingImageDeletionRepository,
                               EntityManager entityManager) {
        this.sportsCenterEntitySynchronizer = sportsCenterEntitySynchronizer;
        this.sportsCenterRepository = sportsCenterRepository;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public List<String> apply(UUID sportsCenterId, SportsCenter plannedSportsCenter) {
        Optional<SportsCenterEntity> optionalSportsCenterEntity = sportsCenterRepository.findLockedById(sportsCenterId);
        if (optionalSportsCenterEntity.isEmpty()) {
            throw new SportsCenterVersionConflictException();
        }
        SportsCenterEntity sportsCenterEntity = optionalSportsCenterEntity.get();
        if (!sportsCenterEntity.getVersion().equals(plannedSportsCenter.version())) {
            throw new SportsCenterVersionConflictException();
        }

        entityManager.lock(sportsCenterEntity, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        deferSynchronizationConstraints();
        List<String> imageKeys = sportsCenterEntitySynchronizer.synchronize(sportsCenterEntity, plannedSportsCenter);
        for (String imageKey : imageKeys) {
            pendingImageDeletionRepository.save(new PendingImageDeletionEntity(imageKey));
        }
        return imageKeys;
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
