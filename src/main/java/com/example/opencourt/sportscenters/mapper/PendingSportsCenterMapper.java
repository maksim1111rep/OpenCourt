package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.cities.controller.response.CityResponse;
import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.springframework.stereotype.Component;

@Component
public class PendingSportsCenterMapper {

    private final CityMapper cityMapper;

    public PendingSportsCenterMapper(CityMapper cityMapper) {
        this.cityMapper = cityMapper;
    }

    public PendingSportsCenterResponse toResponse(SportsCenterEntity entity) {
        CityResponse city = new CityResponse(cityMapper.toModel(entity.getCity()));
        return new PendingSportsCenterResponse(entity.getId(), entity.getName(), city, entity.getAddress(),
                entity.getPhone(), entity.getOwnerId());
    }
}
