package com.example.opencourt.sportscenters.service.admins;

import com.example.opencourt.sportscenters.service.admins.query.SportsCenterAdminsReader;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.mapper.AppUserResponseAssembler;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.persistence.AppUsersRoleEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.repository.AppUsersRoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SportsCenterAdminsReaderTest {

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private AppUsersRoleRepository appUsersRoleRepository;

    @Mock
    private AppUserResponseAssembler appUserResponseAssembler;

    @InjectMocks
    private SportsCenterAdminsReader sportsCenterAdminsReader;

    @Test
    public void shouldReturnAssembledPageWhenAdminsExist() {
        UUID sportsCenterId = UUID.randomUUID();
        int pageNumber = 1, pageSize = 2;
        PageRequest pageable = PageRequest.of(pageNumber, pageSize);
        Long adminId1 = 1L, adminId2 = 2L;
        long expectedTotalElements = 5L;
        Set<UserRole> adminRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserEntity admin1 = new AppUserEntity(adminId1, "Anya1", "encoded-password", adminRoles);
        AppUserEntity admin2 = new AppUserEntity(adminId2, "Boris", "encoded-password", adminRoles);
        Page<AppUserEntity> admins = new PageImpl<>(List.of(admin1, admin2), pageable, expectedTotalElements);
        List<AppUsersRoleEntity> roles = List.of(role(adminId1, UserRole.USER), role(adminId1, UserRole.CENTER_ADMIN),
                role(adminId2, UserRole.USER), role(adminId2, UserRole.CENTER_ADMIN));
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(adminId1, "Anya1", adminRoles),
                new AppUserResponse(adminId2, "Boris", adminRoles));
        Page<AppUserResponse> expectedPage = new PageImpl<>(expectedAdmins, pageable, expectedTotalElements);
        when(appUserRepository.findAllAdminsBySportsCenterId(sportsCenterId, pageable)).thenReturn(admins);
        when(appUsersRoleRepository.findAllRolesByUserIds(List.of(adminId1, adminId2))).thenReturn(roles);
        when(appUserResponseAssembler.toPage(admins, roles)).thenReturn(expectedPage);

        Page<AppUserResponse> actualPage =
                assertDoesNotThrow(() -> sportsCenterAdminsReader.read(pageNumber, pageSize, sportsCenterId));

        assertEquals(expectedPage, actualPage);
        verify(appUserRepository).findAllAdminsBySportsCenterId(sportsCenterId, pageable);
        verify(appUsersRoleRepository).findAllRolesByUserIds(List.of(adminId1, adminId2));
        verify(appUserResponseAssembler).toPage(admins, roles);
    }

    @Test
    public void shouldReturnEmptyPageWhenCenterHasNoAdmins() {
        UUID sportsCenterId = UUID.randomUUID();
        int pageNumber = 0, pageSize = 2;
        PageRequest pageable = PageRequest.of(pageNumber, pageSize);
        long expectedTotalElements = 0L;
        Page<AppUserEntity> admins = new PageImpl<>(List.of(), pageable, expectedTotalElements);
        Page<AppUserResponse> expectedPage = new PageImpl<>(List.of(), pageable, expectedTotalElements);
        when(appUserRepository.findAllAdminsBySportsCenterId(sportsCenterId, pageable)).thenReturn(admins);

        Page<AppUserResponse> actualPage =
                assertDoesNotThrow(() -> sportsCenterAdminsReader.read(pageNumber, pageSize, sportsCenterId));

        assertEquals(expectedPage, actualPage);
        verifyNoInteractions(appUsersRoleRepository, appUserResponseAssembler);
    }

    @Test
    public void shouldPreserveTotalWhenRequestedPageIsBeyondAdmins() {
        UUID sportsCenterId = UUID.randomUUID();
        int pageNumber = 3, pageSize = 2;
        PageRequest pageable = PageRequest.of(pageNumber, pageSize);
        long expectedTotalElements = 5L;
        Page<AppUserEntity> admins = new PageImpl<>(List.of(), pageable, expectedTotalElements);
        Page<AppUserResponse> expectedPage = new PageImpl<>(List.of(), pageable, expectedTotalElements);
        when(appUserRepository.findAllAdminsBySportsCenterId(sportsCenterId, pageable)).thenReturn(admins);

        Page<AppUserResponse> actualPage =
                assertDoesNotThrow(() -> sportsCenterAdminsReader.read(pageNumber, pageSize, sportsCenterId));

        assertEquals(expectedPage, actualPage);
        verifyNoInteractions(appUsersRoleRepository, appUserResponseAssembler);
    }

    private AppUsersRoleEntity role(Long userId, UserRole role) {
        AppUsersRoleEntity entity = new AppUsersRoleEntity();
        ReflectionTestUtils.setField(entity, "userId", userId);
        ReflectionTestUtils.setField(entity, "role", role);
        return entity;
    }
}
