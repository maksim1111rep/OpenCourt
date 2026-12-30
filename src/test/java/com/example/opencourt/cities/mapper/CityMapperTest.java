package com.example.opencourt.cities.mapper;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class CityMapperTest {

    private final CityMapper cityMapper = new CityMapper();

    @Test
    public void shouldMapEntityToModel() {
        UUID cityId = UUID.randomUUID();
        CityEntity cityEntity = new CityEntity(cityId, "City", "Region", 1000);
        City expectedCity = new City(cityId, "City", "Region", 1000);

        City city = assertDoesNotThrow(() -> cityMapper.toModel(cityEntity));

        assertEquals(expectedCity, city);
    }

    @Test
    public void shouldMapModelToEntity() {
        UUID cityId = UUID.randomUUID();
        String cityName = "City", cityRegion = "Region";
        Integer cityPopulation = 1000;
        City city = new City(cityId, cityName, cityRegion, cityPopulation);

        CityEntity cityEntity = assertDoesNotThrow(() -> cityMapper.toEntity(city));

        assertEquals(cityId, cityEntity.getId());
        assertEquals(cityName, cityEntity.getName());
        assertEquals(cityRegion, cityEntity.getRegion());
        assertEquals(cityPopulation, cityEntity.getPopulation());
    }

    @Test
    public void shouldPropagateExceptionWhenCityDataIsInvalid() {
        CityEntity cityEntity = new CityEntity(null, "City", "Region", 1000);

        assertThrows(IllegalArgumentException.class, () -> cityMapper.toModel(cityEntity));
    }
}
