package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import org.springframework.data.repository.CrudRepository;
import org.springframework.transaction.annotation.Transactional;

public interface PendingImageDeletionRepository extends CrudRepository<PendingImageDeletionEntity, Long> {

    @Transactional
    void deleteByImageKey(String imageKey);
}
