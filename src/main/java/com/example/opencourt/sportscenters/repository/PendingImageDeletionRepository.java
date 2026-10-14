package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import org.springframework.data.repository.CrudRepository;

public interface PendingImageDeletionRepository extends CrudRepository<PendingImageDeletionEntity, Long> {
}
