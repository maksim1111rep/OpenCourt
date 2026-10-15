package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.CourtRepository;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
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

    public SportsCenterDeletionTransaction(SportsCenterRepository sportsCenterRepository,
                                          CourtRepository courtRepository, PhotoRepository photoRepository,
                                          PendingImageDeletionRepository pendingImageDeletionRepository) {
        this.sportsCenterRepository = sportsCenterRepository;
        this.courtRepository = courtRepository;
        this.photoRepository = photoRepository;
        this.pendingImageDeletionRepository = pendingImageDeletionRepository;
    }

    @Transactional
    public List<String> delete(UUID sportsCenterId) {
        Optional<SportsCenterEntity> sportsCenter =
                sportsCenterRepository.findLockedById(sportsCenterId);
        if (sportsCenter.isEmpty()) {
            return List.of();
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
