package com.example.opencourt.cities;

import com.example.opencourt.cities.controller.response.CityResponse;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;

import java.util.UUID;

public final class CityFixtures {

    private static final UUID MOSCOW_ID = UUID.fromString("0c5b2444-70a0-4932-980c-b4dc0d3f02b5");
    private static final String MOSCOW_NAME = "Москва";
    private static final String MOSCOW_REGION = "Москва";
    private static final int MOSCOW_POPULATION = 13_010_112;

    private static final UUID SAINT_PETERSBURG_ID = UUID.fromString("c2deb16a-0330-4f05-821f-1d09c93331e6");
    private static final String SAINT_PETERSBURG_NAME = "Санкт-Петербург";
    private static final String SAINT_PETERSBURG_REGION = "Санкт-Петербург";
    private static final int SAINT_PETERSBURG_POPULATION = 5_601_911;

    private CityFixtures() {}

    public static UUID moscowId() {
        return MOSCOW_ID;
    }

    public static City moscow() {
        return new City(MOSCOW_ID, MOSCOW_NAME, MOSCOW_REGION, MOSCOW_POPULATION);
    }

    public static CityEntity moscowEntity() {
        return new CityEntity(MOSCOW_ID, MOSCOW_NAME, MOSCOW_REGION, MOSCOW_POPULATION);
    }

    public static CityResponse moscowResponse() {
        return new CityResponse(MOSCOW_ID, MOSCOW_NAME, MOSCOW_REGION);
    }

    public static UUID saintPetersburgId() {
        return SAINT_PETERSBURG_ID;
    }

    public static City saintPetersburg() {
        return new City(SAINT_PETERSBURG_ID, SAINT_PETERSBURG_NAME, SAINT_PETERSBURG_REGION,
                SAINT_PETERSBURG_POPULATION);
    }

    public static CityEntity saintPetersburgEntity() {
        return new CityEntity(SAINT_PETERSBURG_ID, SAINT_PETERSBURG_NAME, SAINT_PETERSBURG_REGION,
                SAINT_PETERSBURG_POPULATION);
    }

    public static CityResponse saintPetersburgResponse() {
        return new CityResponse(SAINT_PETERSBURG_ID, SAINT_PETERSBURG_NAME, SAINT_PETERSBURG_REGION);
    }
}
