package com.example.opencourt.cities.controller.response;

import com.example.opencourt.cities.model.City;

import java.util.UUID;

public record CityResponse(UUID id, String name, String region) {

    public CityResponse(City city) {
        this(city.id(), city.name(), city.region());
    }
}
