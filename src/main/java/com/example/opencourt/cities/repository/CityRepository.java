package com.example.opencourt.cities.repository;

import com.example.opencourt.cities.persistence.CityEntity;
import org.springframework.data.repository.CrudRepository;

import java.util.UUID;

public interface CityRepository extends CrudRepository<CityEntity, UUID> {
}
