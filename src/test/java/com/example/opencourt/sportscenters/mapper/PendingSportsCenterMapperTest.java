package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.cities.controller.response.CityResponse;
import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowResponse;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PendingSportsCenterMapperTest {

    @Mock
    private CityMapper cityMapper;

    @InjectMocks
    private PendingSportsCenterMapper pendingSportsCenterMapper;

    @Test
    public void shouldMapEntityToResponseWhenOwnerExists() {
        UUID id = UUID.randomUUID();
        String name = "Center", address = "Lenina 1", phone = "+79001234589";
        Long ownerId = 1L;
        CityEntity cityEntity = moscowEntity();
        SportsCenterEntity entity = new SportsCenterEntity(name, cityEntity, address, phone);
        ReflectionTestUtils.setField(entity, "id", id);
        entity.setOwnerId(ownerId);
        when(cityMapper.toModel(cityEntity)).thenReturn(moscow());
        CityResponse expectedCity = moscowResponse();
        PendingSportsCenterResponse expectedResponse = new PendingSportsCenterResponse(
                id, name, expectedCity, address, phone, ownerId);

        PendingSportsCenterResponse result = assertDoesNotThrow(() -> pendingSportsCenterMapper.toResponse(entity));

        verify(cityMapper).toModel(same(cityEntity));
        assertEquals(expectedResponse, result);
    }

    @Test
    public void shouldMapEntityToResponseWhenOwnerIsAbsent() {
        UUID id = UUID.randomUUID();
        String name = "Center", address = "Lenina 1", phone = "+79001234589";
        CityEntity cityEntity = moscowEntity();
        SportsCenterEntity entity = new SportsCenterEntity(name, cityEntity, address, phone);
        ReflectionTestUtils.setField(entity, "id", id);
        when(cityMapper.toModel(cityEntity)).thenReturn(moscow());
        CityResponse expectedCity = moscowResponse();
        PendingSportsCenterResponse expectedResponse = new PendingSportsCenterResponse(
                id, name, expectedCity, address, phone, null);

        PendingSportsCenterResponse result = assertDoesNotThrow(() -> pendingSportsCenterMapper.toResponse(entity));

        verify(cityMapper).toModel(same(cityEntity));
        assertEquals(expectedResponse, result);
    }
}
