package com.example.opencourt.cities.service;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.cities.repository.CityRepository;
import com.example.opencourt.cities.service.exception.CityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CityServiceTest {

    @Mock
    private CityRepository cityRepository;

    @Mock
    private CityMapper cityMapper;

    @InjectMocks
    private CityService cityService;

    @Test
    public void shouldReturnCityWhenCityIsFound() {
        UUID cityId = UUID.randomUUID();
        CityEntity cityEntity = new CityEntity(cityId, "City", "Region", 1000);
        City expectedCity = new City(cityId, "City", "Region", 1000);
        when(cityRepository.findById(cityId)).thenReturn(Optional.of(cityEntity));
        when(cityMapper.toModel(cityEntity)).thenReturn(expectedCity);

        City city = assertDoesNotThrow(() -> cityService.get(cityId));

        assertEquals(expectedCity, city);
        verify(cityRepository).findById(cityId);
        verify(cityMapper).toModel(cityEntity);
    }

    @Test
    public void shouldThrowCityNotFoundExceptionWhenCityIsNotFound() {
        UUID cityId = UUID.randomUUID();
        String expectedMessage = "Could not find City with id: " + cityId;
        when(cityRepository.findById(cityId)).thenReturn(Optional.empty());

        CityNotFoundException exception = assertThrows(CityNotFoundException.class, () -> cityService.get(cityId));

        assertEquals(expectedMessage, exception.getMessage());
        verify(cityRepository).findById(cityId);
        verifyNoInteractions(cityMapper);
    }
}
