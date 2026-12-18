package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class PendingSportsCenterMapperTest {

    private final PendingSportsCenterMapper pendingSportsCenterMapper = new PendingSportsCenterMapper();

    @Test
    public void shouldMapEntityToResponseWhenOwnerExists() {
        UUID id = UUID.randomUUID();
        String name = "Center", city = "Moscow", address = "Lenina 1", phone = "+79001234589";
        Long ownerId = 1L;
        SportsCenterEntity entity = new SportsCenterEntity(name, city, address, phone);
        ReflectionTestUtils.setField(entity, "id", id);
        entity.setOwnerId(ownerId);
        PendingSportsCenterResponse expectedResponse = new PendingSportsCenterResponse(
                id, name, city, address, phone, ownerId);

        PendingSportsCenterResponse result = assertDoesNotThrow(() -> pendingSportsCenterMapper.toResponse(entity));

        assertEquals(expectedResponse, result);
    }

    @Test
    public void shouldMapEntityToResponseWhenOwnerIsAbsent() {
        UUID id = UUID.randomUUID();
        String name = "Center", city = "Moscow", address = "Lenina 1", phone = "+79001234589";
        SportsCenterEntity entity = new SportsCenterEntity(name, city, address, phone);
        ReflectionTestUtils.setField(entity, "id", id);
        PendingSportsCenterResponse expectedResponse = new PendingSportsCenterResponse(
                id, name, city, address, phone, null);

        PendingSportsCenterResponse result = assertDoesNotThrow(() -> pendingSportsCenterMapper.toResponse(entity));

        assertEquals(expectedResponse, result);
    }
}
