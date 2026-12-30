package com.example.opencourt.cities.service;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.cities.repository.CityRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class CityServiceIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CityService cityService;

    @Autowired
    private CityRepository cityRepository;

    @Test
    public void shouldReturnCityWhenCityIsPersisted() {
        UUID cityId = UUID.randomUUID();
        cityRepository.save(new CityEntity(cityId, "City", "Region", 1000));
        City expectedCity = new City(cityId, "City", "Region", 1000);

        City city = assertDoesNotThrow(() -> cityService.get(cityId));

        assertEquals(expectedCity, city);
    }
}
