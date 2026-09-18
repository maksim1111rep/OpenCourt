package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.springframework.data.repository.CrudRepository;

import java.util.UUID;

public interface SportsCenterRepository extends CrudRepository<SportsCenterEntity, UUID> {
}
