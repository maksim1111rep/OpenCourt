package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SportsCenterRepository extends CrudRepository<SportsCenterEntity, UUID> {

    Optional<SportsCenterEntity> findByIdAndApprovedTrue(UUID id);

    @Query(value = "SELECT * FROM sports_center WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<SportsCenterEntity> findByIdForUpdate(@Param("id") UUID id);
}
