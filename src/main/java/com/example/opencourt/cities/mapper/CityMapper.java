package com.example.opencourt.cities.mapper;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import org.springframework.stereotype.Component;

@Component
public class CityMapper {

    public City toModel(CityEntity entity) {
        return new City(entity.getId(), entity.getName(), entity.getRegion(), entity.getPopulation());
    }

    public CityEntity toEntity(City city) {
        return new CityEntity(city.id(), city.name(), city.region(), city.population());
    }
}
