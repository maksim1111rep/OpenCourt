package com.example.opencourt.sportscenters.controller.response;

import java.util.UUID;

public record PendingSportsCenterResponse(
        UUID id,
        String name,
        String city,
        String address,
        String phone,
        Long ownerId
) {}
