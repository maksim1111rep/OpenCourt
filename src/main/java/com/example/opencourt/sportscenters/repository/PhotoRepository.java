package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PhotoRepository extends CrudRepository<PhotoEntity, UUID> {
    Optional<PhotoEntity> findByName(String name);
}
