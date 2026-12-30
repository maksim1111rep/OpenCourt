package com.example.opencourt.cities.service;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.cities.repository.CityRepository;
import com.example.opencourt.cities.service.exception.CityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CityService {

    private final CityRepository cityRepository;
    private final CityMapper cityMapper;

    public CityService(CityRepository cityRepository, CityMapper cityMapper) {
        this.cityRepository = cityRepository;
        this.cityMapper = cityMapper;
    }

    @Transactional(readOnly = true)
    public City get(UUID cityId) {
        CityEntity cityEntity = cityRepository.findById(cityId)
                .orElseThrow(() -> new CityNotFoundException(cityId));
        return cityMapper.toModel(cityEntity);
    }
}
