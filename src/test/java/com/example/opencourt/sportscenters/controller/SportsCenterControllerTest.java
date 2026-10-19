package com.example.opencourt.sportscenters.controller;

import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SportsCenterControllerTest {

    @Mock
    private SportsCenterService sportsCenterService;

    @InjectMocks
    private SportsCenterController sportsCenterController;

    @Test
    public void shouldReturnSportsCenterWhenIdExists() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenter expectedSportsCenter = mock(SportsCenter.class);
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.of(expectedSportsCenter));

        ResponseEntity<SportsCenter> response = sportsCenterController.getSportsCenter(sportsCenterId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertSame(expectedSportsCenter, response.getBody());
        verify(sportsCenterService).get(sportsCenterId);
    }

    @Test
    public void shouldReturnNotFoundWhenSportsCenterIdDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.empty());

        ResponseEntity<SportsCenter> response = sportsCenterController.getSportsCenter(sportsCenterId);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNull(response.getBody());
        verify(sportsCenterService).get(sportsCenterId);
    }
}
