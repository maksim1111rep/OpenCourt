package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PhotoRepository extends CrudRepository<PhotoEntity, UUID> {
    Optional<PhotoEntity> findByName(String name);

    @Query(value = "SELECT name FROM photos p WHERE p.court_id = :courtId", nativeQuery = true)
    List<String> findNameByCourtId(@Param("courtId") UUID courtId);
}
