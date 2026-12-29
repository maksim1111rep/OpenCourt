package com.example.opencourt.sportscenters.controller.response;

import com.example.opencourt.cities.controller.response.CityResponse;

import java.util.UUID;

public record PendingSportsCenterResponse(
        UUID id,
        String name,
        CityResponse city,
        String address,
        String phone,
        Long ownerId
) {}
