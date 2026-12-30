package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.response.AdminSportsCenterResponse;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.mapper.PendingSportsCenterMapper;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowResponse;
import static com.example.opencourt.cities.CityFixtures.saintPetersburgEntity;
import static com.example.opencourt.cities.CityFixtures.saintPetersburgResponse;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AdminSportsCenterServiceTest {

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private PendingSportsCenterMapper pendingSportsCenterMapper;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private SportsCenterMapper sportsCenterMapper;

    @InjectMocks
    private AdminSportsCenterService adminSportsCenterService;

    @Test
    public void shouldReturnMappedPageWhenPendingCentersExist() {
        int pageNumber = 1, pageSize = 2, expectedTotalPages = 3;
        long totalElements = 5;
        Pageable expectedPageable = PageRequest.of(pageNumber, pageSize, Sort.by("name", "id").ascending());
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID();
        String name1 = "Center 1", address1 = "Lenina 1", phone1 = "+79001234567";
        String name2 = "Center 2", address2 = "Nevsky 1", phone2 = "+79001234568";
        Long ownerId = 1L;
        SportsCenterEntity sportsCenter1 = new SportsCenterEntity(name1, moscowEntity(), address1, phone1);
        SportsCenterEntity sportsCenter2 = new SportsCenterEntity(name2, saintPetersburgEntity(), address2, phone2);
        PendingSportsCenterResponse response1 = new PendingSportsCenterResponse(
                id1, name1, moscowResponse(), address1, phone1, ownerId);
        PendingSportsCenterResponse response2 = new PendingSportsCenterResponse(
                id2, name2, saintPetersburgResponse(), address2, phone2, null);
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

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldReturnCenterResponseWhenCenterExists(boolean approved) {
        UUID sportsCenterId = UUID.randomUUID();
        Long version = 5L, ownerId = 10L;
        String name = "Center", address = "Lenina 1", phone = "+79001234567";
        WeekSchedule weekSchedule = new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(null),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(null),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(null)));
        List<Court> courts = List.of(
                new Court(UUID.randomUUID(), "Court 1", (short) 1, null, null, null, null, null, null, List.of()),
                new Court(UUID.randomUUID(), "Court 2", (short) 2, null, null, null, null, null, null, List.of()));
        SportsCenterEntity sportsCenterEntity = sportsCenter(version, approved);
        ReflectionTestUtils.setField(sportsCenterEntity, "id", sportsCenterId);
        sportsCenterEntity.setOwnerId(ownerId);
        SportsCenter sportsCenter = new SportsCenter(sportsCenterId, version, approved, ownerId, name, moscow(),
                address, weekSchedule, phone, courts);
        AdminSportsCenterResponse expectedResponse = new AdminSportsCenterResponse(sportsCenterId, version, approved,
                ownerId, name, moscowResponse(), address, weekSchedule, phone, courts);
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(sportsCenter);

        AdminSportsCenterResponse result = assertDoesNotThrow(() -> adminSportsCenterService.get(sportsCenterId));

        assertEquals(expectedResponse, result);
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verify(sportsCenterMapper).toModel(sportsCenterEntity);
    }

    @Test
    public void shouldRejectGetWhenCenterDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        String expectedMessage = "Could not find SportsCenter with id: " + sportsCenterId;
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.empty());

        SportsCenterNotFoundException exception = assertThrows(SportsCenterNotFoundException.class,
                () -> adminSportsCenterService.get(sportsCenterId));

        assertEquals(expectedMessage, exception.getMessage());
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verifyNoInteractions(sportsCenterMapper);
    }

    @Test
    public void shouldPropagateExceptionWhenCenterMappingFails() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = sportsCenter(5L, false);
        IllegalArgumentException expectedException = new IllegalArgumentException("Mapping failed");
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenThrow(expectedException);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> adminSportsCenterService.get(sportsCenterId));

        assertSame(expectedException, exception);
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verify(sportsCenterMapper).toModel(sportsCenterEntity);
    }

    @Test
    public void shouldApproveCenterWhenVersionMatches() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, version = 5L;
        SportsCenterEntity center = sportsCenter(version, false);
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password", Set.of(UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(centerId)).thenReturn(Optional.of(center));

        assertDoesNotThrow(() -> adminSportsCenterService.approve(centerId, version, userId));

        assertTrue(center.isApproved());
        InOrder repositories = inOrder(appUserRepository, sportsCenterRepository);
        repositories.verify(appUserRepository).findByIdForShare(userId);
        repositories.verify(sportsCenterRepository).findByIdForUpdate(centerId);
    }

    @Test
    public void shouldRejectApprovalWhenUserDoesNotExist() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, version = 5L;
        String expectedMessage = "User was not found";
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.empty());

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> adminSportsCenterService.approve(centerId, version, userId));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(userId);
        verifyNoInteractions(sportsCenterRepository);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CENTER_CREATOR", "CENTER_ADMIN"})
    public void shouldRejectApprovalWhenUserHasNoHeadAdminRole(UserRole role) {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, version = 5L;
        String expectedMessage = "User does not have permission to approve a sports center";
        AppUserEntity user = new AppUserEntity(userId, "user", "encoded-password", Set.of(role));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> adminSportsCenterService.approve(centerId, version, userId));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(userId);
        verifyNoInteractions(sportsCenterRepository);
    }

    @Test
    public void shouldRejectApprovalWhenCenterDoesNotExist() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, version = 5L;
        String expectedMessage = "Could not find SportsCenter with id: " + centerId;
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password", Set.of(UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(centerId)).thenReturn(Optional.empty());

        SportsCenterNotFoundException exception = assertThrows(SportsCenterNotFoundException.class,
                () -> adminSportsCenterService.approve(centerId, version, userId));

        assertEquals(expectedMessage, exception.getMessage());
        InOrder repositories = inOrder(appUserRepository, sportsCenterRepository);
        repositories.verify(appUserRepository).findByIdForShare(userId);
        repositories.verify(sportsCenterRepository).findByIdForUpdate(centerId);
    }

    @Test
    public void shouldRejectApprovalWhenVersionIsMissing() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, version = 5L;
        String expectedMessage = "Sports center version is required";
        SportsCenterEntity center = sportsCenter(version, false);
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password", Set.of(UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(centerId)).thenReturn(Optional.of(center));

        SportsCenterVersionRequiredException exception = assertThrows(SportsCenterVersionRequiredException.class,
                () -> adminSportsCenterService.approve(centerId, null, userId));

        assertEquals(expectedMessage, exception.getMessage());
        assertFalse(center.isApproved());
        InOrder repositories = inOrder(appUserRepository, sportsCenterRepository);
        repositories.verify(appUserRepository).findByIdForShare(userId);
        repositories.verify(sportsCenterRepository).findByIdForUpdate(centerId);
    }

    @Test
    public void shouldRejectApprovalWhenVersionIsStale() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, currentVersion = 6L, expectedVersion = 5L;
        String expectedMessage = "Sports center was changed while you were editing it";
        SportsCenterEntity center = sportsCenter(currentVersion, false);
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password", Set.of(UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(centerId)).thenReturn(Optional.of(center));

        SportsCenterVersionConflictException exception = assertThrows(SportsCenterVersionConflictException.class,
                () -> adminSportsCenterService.approve(centerId, expectedVersion, userId));

        assertEquals(expectedMessage, exception.getMessage());
        assertFalse(center.isApproved());
        InOrder repositories = inOrder(appUserRepository, sportsCenterRepository);
        repositories.verify(appUserRepository).findByIdForShare(userId);
        repositories.verify(sportsCenterRepository).findByIdForUpdate(centerId);
    }

    @Test
    public void shouldSucceedWhenCenterIsAlreadyApprovedAndVersionMatches() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, version = 6L;
        SportsCenterEntity center = sportsCenter(version, true);
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password", Set.of(UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(centerId)).thenReturn(Optional.of(center));

        assertDoesNotThrow(() -> adminSportsCenterService.approve(centerId, version, userId));

        assertTrue(center.isApproved());
        InOrder repositories = inOrder(appUserRepository, sportsCenterRepository);
        repositories.verify(appUserRepository).findByIdForShare(userId);
        repositories.verify(sportsCenterRepository).findByIdForUpdate(centerId);
    }

    @Test
    public void shouldRejectRepeatedApprovalWhenVersionIsStale() {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, currentVersion = 6L, expectedVersion = 5L;
        SportsCenterEntity center = sportsCenter(currentVersion, true);
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password", Set.of(UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(centerId)).thenReturn(Optional.of(center));

        assertThrows(SportsCenterVersionConflictException.class,
                () -> adminSportsCenterService.approve(centerId, expectedVersion, userId));

        assertTrue(center.isApproved());
    }

    private SportsCenterEntity sportsCenter(Long version, boolean approved) {
        SportsCenterEntity center = new SportsCenterEntity("Center", moscowEntity(), "Lenina 1", "+79001234567");
        ReflectionTestUtils.setField(center, "version", version);
        if (approved) {
            center.approve();
        }
        return center;
    }
}
