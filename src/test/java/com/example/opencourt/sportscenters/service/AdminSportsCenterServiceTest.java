package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.mapper.PendingSportsCenterMapper;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AdminSportsCenterServiceTest {

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private PendingSportsCenterMapper pendingSportsCenterMapper;

    @InjectMocks
    private AdminSportsCenterService adminSportsCenterService;

    @Test
    public void shouldReturnMappedPageWhenPendingCentersExist() {
        int pageNumber = 1, pageSize = 2, expectedTotalPages = 3;
        long totalElements = 5;
        Pageable expectedPageable = PageRequest.of(pageNumber, pageSize, Sort.by("name", "id").ascending());
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID();
        String name1 = "Center 1", city1 = "Moscow", address1 = "Lenina 1", phone1 = "+79001234567";
        String name2 = "Center 2", city2 = "Saint Petersburg", address2 = "Nevsky 1", phone2 = "+79001234568";
        Long ownerId = 1L;
        SportsCenterEntity sportsCenter1 = new SportsCenterEntity(name1, city1, address1, phone1);
        SportsCenterEntity sportsCenter2 = new SportsCenterEntity(name2, city2, address2, phone2);
        PendingSportsCenterResponse response1 = new PendingSportsCenterResponse(
                id1, name1, city1, address1, phone1, ownerId);
        PendingSportsCenterResponse response2 = new PendingSportsCenterResponse(
                id2, name2, city2, address2, phone2, null);
        List<PendingSportsCenterResponse> expectedContent = List.of(response1, response2);
        Page<SportsCenterEntity> entityPage =
                new PageImpl<>(List.of(sportsCenter1, sportsCenter2), expectedPageable, totalElements);
        when(sportsCenterRepository.findAllByApprovedFalse(expectedPageable)).thenReturn(entityPage);
        when(pendingSportsCenterMapper.toResponse(sportsCenter1)).thenReturn(response1);
        when(pendingSportsCenterMapper.toResponse(sportsCenter2)).thenReturn(response2);

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(pageNumber, pageSize));

        assertEquals(expectedContent, result.getContent());
        assertEquals(pageNumber, result.getNumber());
        assertEquals(pageSize, result.getSize());
        assertEquals(totalElements, result.getTotalElements());
        assertEquals(expectedTotalPages, result.getTotalPages());
        verify(sportsCenterRepository).findAllByApprovedFalse(expectedPageable);
        verify(pendingSportsCenterMapper).toResponse(sportsCenter1);
        verify(pendingSportsCenterMapper).toResponse(sportsCenter2);
    }

    @Test
    public void shouldReturnEmptyPageWhenRequestedPageHasNoContent() {
        int pageNumber = 3, pageSize = 2, expectedTotalPages = 3;
        long totalElements = 5;
        Pageable expectedPageable = PageRequest.of(pageNumber, pageSize, Sort.by("name", "id").ascending());
        List<PendingSportsCenterResponse> expectedContent = List.of();
        Page<SportsCenterEntity> entityPage = new PageImpl<>(List.of(), expectedPageable, totalElements);
        when(sportsCenterRepository.findAllByApprovedFalse(expectedPageable)).thenReturn(entityPage);

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(pageNumber, pageSize));

        assertEquals(expectedContent, result.getContent());
        assertEquals(pageNumber, result.getNumber());
        assertEquals(pageSize, result.getSize());
        assertEquals(totalElements, result.getTotalElements());
        assertEquals(expectedTotalPages, result.getTotalPages());
        verify(sportsCenterRepository).findAllByApprovedFalse(expectedPageable);
        verifyNoInteractions(pendingSportsCenterMapper);
    }
}
