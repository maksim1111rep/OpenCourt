package com.example.opencourt.cities.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

public class CityTest {

    @Test
    public void shouldCreateCityWhenFieldsAreValid() {
        UUID cityId = UUID.randomUUID();
        String expectedName = "City";
        String expectedRegion = "Region";
        Integer expectedPopulation = 1000;

        City city = assertDoesNotThrow(() -> new City(cityId, "City", "Region", 1000));

        assertEquals(cityId, city.id());
        assertEquals(expectedName, city.name());
        assertEquals(expectedRegion, city.region());
        assertEquals(expectedPopulation, city.population());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenIdIsNull() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new City(null, "City", "Region", 1000));

        assertEquals("City ID must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    public void shouldThrowIllegalArgumentExceptionWhenNameIsInvalid(String name, String expectedMessage) {
        UUID cityId = UUID.randomUUID();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new City(cityId, name, "Region", 1000));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldCreateCityWhenNameHas256Characters() {
        UUID cityId = UUID.randomUUID();
        String expectedName = "a".repeat(256);

        City city = assertDoesNotThrow(() -> new City(cityId, expectedName, "Region", 1000));

        assertEquals(expectedName, city.name());
    }

    @ParameterizedTest
    @MethodSource("invalidRegions")
    public void shouldThrowIllegalArgumentExceptionWhenRegionIsInvalid(String region, String expectedMessage) {
        UUID cityId = UUID.randomUUID();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new City(cityId, "City", region, 1000));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldCreateCityWhenRegionHas256Characters() {
        UUID cityId = UUID.randomUUID();
        String expectedRegion = "a".repeat(256);

        City city = assertDoesNotThrow(() -> new City(cityId, "City", expectedRegion, 1000));

        assertEquals(expectedRegion, city.region());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenPopulationIsNull() {
        UUID cityId = UUID.randomUUID();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new City(cityId, "City", "Region", null));

        assertEquals("Population must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    public void shouldThrowIllegalArgumentExceptionWhenPopulationIsNotPositive(int population) {
        UUID cityId = UUID.randomUUID();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new City(cityId, "City", "Region", population));

        assertEquals("Population must be greater than 0", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, Integer.MAX_VALUE})
    public void shouldCreateCityWhenPopulationIsPositive(int population) {
        UUID cityId = UUID.randomUUID();

        City city = assertDoesNotThrow(() -> new City(cityId, "City", "Region", population));

        assertEquals(population, city.population());
    }

    private static Stream<Arguments> invalidNames() {
        return Stream.of(
                Arguments.of(null, "Name of city must not be null"),
                Arguments.of("", "Name of city must not be blank"),
                Arguments.of(" ", "Name of city must not be blank"),
                Arguments.of("   ", "Name of city must not be blank"),
                Arguments.of("\n", "Name of city must not be blank"),
                Arguments.of("\r", "Name of city must not be blank"),
                Arguments.of("\n\r\n", "Name of city must not be blank"),
                Arguments.of("a".repeat(257), "Name of city must not be longer than 256 characters"));
    }

    private static Stream<Arguments> invalidRegions() {
        return Stream.of(
                Arguments.of(null, "Region of city must not be null"),
                Arguments.of("", "Region of city must not be blank"),
                Arguments.of(" ", "Region of city must not be blank"),
                Arguments.of("   ", "Region of city must not be blank"),
                Arguments.of("\n", "Region of city must not be blank"),
                Arguments.of("\r", "Region of city must not be blank"),
                Arguments.of("\n\r\n", "Region of city must not be blank"),
                Arguments.of("a".repeat(257), "Region of city must not be longer than 256 characters"));
    }
}
