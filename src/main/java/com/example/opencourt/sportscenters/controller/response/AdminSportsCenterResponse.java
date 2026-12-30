package com.example.opencourt.sportscenters.controller.response;

import com.example.opencourt.cities.controller.response.CityResponse;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;

import java.util.List;
import java.util.UUID;

public record AdminSportsCenterResponse(
        UUID id,
        Long version,
        boolean approved,
        Long ownerId,
        String name,
        CityResponse city,
        String address,
        WeekSchedule weekSchedule,
        String phone,
        List<Court> courts
) {
    public AdminSportsCenterResponse(SportsCenter sportsCenter) {
        this(sportsCenter.id(), sportsCenter.version(), sportsCenter.approved(), sportsCenter.ownerId(),
                sportsCenter.name(), new CityResponse(sportsCenter.city()), sportsCenter.address(),
                sportsCenter.weekSchedule(), sportsCenter.phone(), sportsCenter.courts());
    }
}
