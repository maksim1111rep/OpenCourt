package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.service.CityService;
import com.example.opencourt.cities.service.exception.CityNotFoundException;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.saintPetersburg;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SportsCenterPlannerTest {

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private SportsCenterMapper sportsCenterMapper;

    @Mock
    private SportsCenterUpdater sportsCenterUpdater;

    @Mock
    private CityService cityService;

    @InjectMocks
    private SportsCenterPlanner sportsCenterPlanner;

    @Test
    public void shouldUseCurrentCityWhenCityIdIsAbsent() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        SportsCenter currentSportsCenter = sportsCenter(sportsCenterId, "Center", moscow());
        SportsCenter expectedSportsCenter = sportsCenter(sportsCenterId, "Updated Center", moscow());
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(currentSportsCenter);
        when(sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(), metadataByTempId))
                .thenReturn(expectedSportsCenter);

        SportsCenter actualSportsCenter = assertDoesNotThrow(
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertEquals(expectedSportsCenter, actualSportsCenter);
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verify(sportsCenterMapper).toModel(sportsCenterEntity);
        verify(sportsCenterUpdater).update(currentSportsCenter, request, currentSportsCenter.city(), metadataByTempId);
        verifyNoInteractions(cityService);
        verifyNoMoreInteractions(sportsCenterRepository, sportsCenterMapper, sportsCenterUpdater);
    }

    @Test
    public void shouldUseRequestedCityWhenCityIdIsPresent() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        City updatedCity = saintPetersburg();
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(updatedCity.id());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        SportsCenter currentSportsCenter = sportsCenter(sportsCenterId, "Center", moscow());
        SportsCenter expectedSportsCenter = sportsCenter(sportsCenterId, "Updated Center", updatedCity);
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(currentSportsCenter);
        when(cityService.get(updatedCity.id())).thenReturn(updatedCity);
        when(sportsCenterUpdater.update(currentSportsCenter, request, updatedCity, metadataByTempId))
                .thenReturn(expectedSportsCenter);

        SportsCenter actualSportsCenter = assertDoesNotThrow(
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertEquals(expectedSportsCenter, actualSportsCenter);
        verify(cityService).get(updatedCity.id());
        verify(sportsCenterUpdater).update(eq(currentSportsCenter), eq(request), same(updatedCity),
                eq(metadataByTempId));
    }

    @Test
    public void shouldStopPlanningWhenCityIsNotFound() {
        UUID sportsCenterId = UUID.randomUUID();
        UUID unknownCityId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(unknownCityId);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        SportsCenter currentSportsCenter = sportsCenter(sportsCenterId, "Center", moscow());
        CityNotFoundException expectedException = new CityNotFoundException(unknownCityId);
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(currentSportsCenter);
        when(cityService.get(unknownCityId)).thenThrow(expectedException);

        CityNotFoundException actualException = assertThrows(CityNotFoundException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertSame(expectedException, actualException);
        verify(cityService).get(unknownCityId);
        verifyNoInteractions(sportsCenterUpdater);
    }

    @Test
    public void shouldThrowNotFoundExceptionWhenSportsCenterDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(UUID.randomUUID());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.empty());

        SportsCenterNotFoundException exception = assertThrows(SportsCenterNotFoundException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertEquals("Could not find SportsCenter with id: " + sportsCenterId, exception.getMessage());
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verifyNoMoreInteractions(sportsCenterRepository);
        verifyNoInteractions(sportsCenterMapper, sportsCenterUpdater, cityService);
    }

    @Test
    public void shouldThrowVersionRequiredExceptionWhenSportsCenterExistsAndVersionIsMissing() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(UUID.randomUUID());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));

        SportsCenterVersionRequiredException exception = assertThrows(SportsCenterVersionRequiredException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, null));

        assertEquals("Sports center version is required", exception.getMessage());
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verifyNoMoreInteractions(sportsCenterRepository);
        verifyNoInteractions(sportsCenterMapper, sportsCenterUpdater, cityService);
    }

    @Test
    public void shouldThrowVersionConflictExceptionWhenVersionsDoNotMatch() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        Long actualVersion = 6L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(UUID.randomUUID());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(actualVersion);

        SportsCenterVersionConflictException exception = assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertEquals("Sports center was changed while you were editing it", exception.getMessage());
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verifyNoInteractions(sportsCenterMapper, sportsCenterUpdater, cityService);
    }

    @Test
    public void shouldPropagateExceptionWhenFindingSportsCenterFails() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(UUID.randomUUID());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        RuntimeException expectedException = new RuntimeException("Could not find sports center");
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertSame(expectedException, actualException);
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verifyNoInteractions(sportsCenterMapper, sportsCenterUpdater, cityService);
    }

    @Test
    public void shouldPropagateExceptionWhenMappingSportsCenterFails() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        request.setCityId(UUID.randomUUID());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        RuntimeException expectedException = new RuntimeException("Could not map sports center");
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertSame(expectedException, actualException);
        verify(sportsCenterMapper).toModel(sportsCenterEntity);
        verifyNoInteractions(sportsCenterUpdater, cityService);
    }

    @Test
    public void shouldPropagateExceptionWhenUpdatingSportsCenterFails() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        PatchSportsCenterRequest request = patchSportsCenterRequest();
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        SportsCenter currentSportsCenter = sportsCenter(sportsCenterId, "Center", moscow());
        RuntimeException expectedException = new RuntimeException("Could not update sports center");
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(currentSportsCenter);
        when(sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(), metadataByTempId))
                .thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterPlanner.plan(sportsCenterId, request, metadataByTempId, expectedVersion));

        assertSame(expectedException, actualException);
        verify(sportsCenterUpdater).update(currentSportsCenter, request, currentSportsCenter.city(), metadataByTempId);
    }

    private static PatchSportsCenterRequest patchSportsCenterRequest() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName("Updated Center");
        return request;
    }

    private static Map<UUID, PreparedPhotoMetadata> metadataByTempId() {
        return Map.of(UUID.randomUUID(), new PreparedPhotoMetadata("photo.jpg", "image/jpeg", 100L));
    }

    private static SportsCenter sportsCenter(UUID id, String name, City city) {
        return new SportsCenter(id, 5L, false, 5L, name, city, "Lenina 1", weekSchedule(),
                "+79001234567", List.of());
    }

    private static WeekSchedule weekSchedule() {
        return new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(null),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(null),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(null)));
    }
}
