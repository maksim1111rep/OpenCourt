package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.CourtEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CourtRepository extends CrudRepository<CourtEntity, UUID> {

    @Query(value = "SELECT id FROM courts c WHERE c.sports_center_id = :sportsCenterId", nativeQuery = true)
    List<UUID> findIdBySportsCenterId(@Param("sportsCenterId") UUID sportsCenterId);
}
