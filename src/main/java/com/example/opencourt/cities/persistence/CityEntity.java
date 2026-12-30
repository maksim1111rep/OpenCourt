package com.example.opencourt.cities.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "city")
public class CityEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "region", nullable = false, length = 256)
    private String region;

    @Column(name = "population", nullable = false)
    private Integer population;

    public CityEntity() {}

    public CityEntity(UUID id, String name, String region, Integer population) {
        this.id = id;
        this.name = name;
        this.region = region;
        this.population = population;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getRegion() {
        return region;
    }

    public Integer getPopulation() {
        return population;
    }
}
