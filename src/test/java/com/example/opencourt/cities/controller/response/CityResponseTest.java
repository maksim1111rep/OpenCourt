package com.example.opencourt.cities.controller.response;

import com.example.opencourt.cities.model.City;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CityResponseTest {

    @Test
    void shouldCopyResponseFieldsWhenCreatedFromCity() {
        UUID cityId = UUID.randomUUID();
        String cityName = "City";
        String cityRegion = "Region";
        City city = new City(cityId, cityName, cityRegion, 1000);
        CityResponse expectedResponse = new CityResponse(cityId, cityName, cityRegion);

        CityResponse result = assertDoesNotThrow(() -> new CityResponse(city));

        assertEquals(expectedResponse, result);
    }
}
