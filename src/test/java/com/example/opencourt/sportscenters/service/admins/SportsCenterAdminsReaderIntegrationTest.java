package com.example.opencourt.sportscenters.service.admins;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.admins.query.SportsCenterAdminsReader;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterAdminsReaderIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private SportsCenterAdminsReader sportsCenterAdminsReader;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    public void shouldReturnOnlyAssignedAdminsWithAllRolesWhenReadingCenter() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        Long borisId = user("Boris", UserRole.CENTER_ADMIN, UserRole.HEAD_ADMIN);
        Long otherAdminId = user("Vitya", UserRole.CENTER_ADMIN);
        user("Ivan1", UserRole.CENTER_ADMIN);
        UUID sportsCenterId = sportsCenter("Center", ownerId, Set.of(anyaId, borisId));
        sportsCenter("Other Center", ownerId, Set.of(otherAdminId));
        Set<UserRole> expectedAnyaRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        Set<UserRole> expectedBorisRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.HEAD_ADMIN);
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(anyaId, "Anya1", expectedAnyaRoles),
                new AppUserResponse(borisId, "Boris", expectedBorisRoles));
        int pageNumber = 0, pageSize = 10, expectedTotalCount = 2;
        Pageable pageable = PageRequest.of(pageNumber, pageSize);
        Page<AppUserResponse> expectedPage = new PageImpl<>(expectedAdmins, pageable, expectedTotalCount);

        Page<AppUserResponse> actualPage = assertDoesNotThrow(
                () -> sportsCenterAdminsReader.read(pageNumber, pageSize, sportsCenterId));

        assertEquals(expectedPage, actualPage);
    }

    @Test
    public void shouldSortByUsernameIgnoringCaseThenIdWhenReadingAdmins() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long borisId = user("Boris", UserRole.CENTER_ADMIN);
        Long anyaId = user("anya1", UserRole.CENTER_ADMIN);
        Long otherAnyaId = user("Anya1", UserRole.CENTER_ADMIN);
        UUID sportsCenterId = sportsCenter("Center", ownerId, Set.of(borisId, anyaId, otherAnyaId));
        List<Long> expectedAdminIds = List.of(anyaId, otherAnyaId, borisId);

        Page<AppUserResponse> actualPage = assertDoesNotThrow(
                () -> sportsCenterAdminsReader.read(0, 10, sportsCenterId));

        assertEquals(expectedAdminIds, actualPage.getContent().stream().map(AppUserResponse::id).toList());
    }

    @Test
    public void shouldReturnRequestedPagesWithTotalWhenAdminsExceedPageSize() {
        String ownerName = "owner", vityaName = "Vitya", ivanName = "Ivan1";
        String dimaName = "Dima1", borisName = "Boris", anyaName = "Anya1";
        Long ownerId = user(ownerName, UserRole.CENTER_CREATOR);
        Long anyaId = user(anyaName, UserRole.CENTER_ADMIN);
        Long borisId = user(borisName, UserRole.CENTER_ADMIN);
        Long dimaId = user(dimaName, UserRole.CENTER_ADMIN);
        Long ivanId = user(ivanName, UserRole.CENTER_ADMIN);
        Long vityaId = user(vityaName, UserRole.CENTER_ADMIN);
        UUID sportsCenterId = sportsCenter("Center", ownerId, Set.of(anyaId, borisId, dimaId, ivanId, vityaId));
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(anyaId, anyaName, expectedRoles),
                new AppUserResponse(borisId, borisName, expectedRoles),
                new AppUserResponse(dimaId, dimaName, expectedRoles),
                new AppUserResponse(ivanId, ivanName, expectedRoles),
                new AppUserResponse(vityaId, vityaName, expectedRoles));
        long expectedTotalElements = 5L;
        int pageNumber1 = 0, pageNumber2 = 1, pageNumber3 = 2, pageSize = 2;
        Page<AppUserResponse> expectedFirstPage = new PageImpl<>(
                expectedAdmins.subList(0, 2), PageRequest.of(pageNumber1, pageSize), expectedTotalElements);
        Page<AppUserResponse> expectedSecondPage = new PageImpl<>(
                expectedAdmins.subList(2, 4), PageRequest.of(pageNumber2, pageSize), expectedTotalElements);
        Page<AppUserResponse> expectedLastPage = new PageImpl<>(
                expectedAdmins.subList(4, 5), PageRequest.of(pageNumber3, pageSize), expectedTotalElements);

        Page<AppUserResponse> firstPage = assertDoesNotThrow(
                () -> sportsCenterAdminsReader.read(pageNumber1, pageSize, sportsCenterId));
        Page<AppUserResponse> secondPage =
                assertDoesNotThrow(() -> sportsCenterAdminsReader.read(pageNumber2, pageSize, sportsCenterId));
        Page<AppUserResponse> lastPage = assertDoesNotThrow(
                () -> sportsCenterAdminsReader.read(pageNumber3, pageSize, sportsCenterId));

        assertEquals(expectedFirstPage, firstPage);
        assertEquals(expectedSecondPage, secondPage);
        assertEquals(expectedLastPage, lastPage);
    }

    private Long user(String username, UserRole... roles) {
        AppUserEntity user = new AppUserEntity(username, "encoded-password");
        for (UserRole role : roles) {
            user.addRole(role);
        }
        return appUserRepository.save(user).getId();
    }

    private UUID sportsCenter(String name, Long ownerId, Set<Long> adminIds) {
        SportsCenterEntity center = new SportsCenterEntity(name, "Moscow", "Lenina 1", "+79001234567");
        center.setOwnerId(ownerId);
        for (Long adminId : adminIds) {
            center.addAdmin(adminId);
        }
        return sportsCenterRepository.save(center).getId();
    }
}
