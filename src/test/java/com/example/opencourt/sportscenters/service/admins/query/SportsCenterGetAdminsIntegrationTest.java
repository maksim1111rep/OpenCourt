package com.example.opencourt.sportscenters.service.admins.query;

import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterGetAdminsIntegrationTest {

    @Container
    @ServiceConnection
    private final static PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private SportsCenterService sportsCenterService;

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

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"HEAD_ADMIN", "CENTER_CREATOR"})
    public void shouldReturnAdminsResponseWhenUserHasReadAccess(UserRole requestingRole) {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long requestingUserId;
        if (requestingRole == UserRole.HEAD_ADMIN) {
            requestingUserId = user("admin", UserRole.HEAD_ADMIN);
        } else {
            requestingUserId = ownerId;
        }
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        Long borisId = user("Boris", UserRole.CENTER_ADMIN, UserRole.HEAD_ADMIN);
        Long otherAdminId = user("Vitya", UserRole.CENTER_ADMIN);
        user("Ivan1", UserRole.CENTER_ADMIN);
        UUID sportsCenterId = sportsCenter("Center", ownerId, Set.of(anyaId, borisId));
        sportsCenter("Other Center", ownerId, Set.of(otherAdminId));
        Long expectedVersion = 3L;
        jdbcTemplate.update("UPDATE sports_center SET version = ? WHERE id = ?", expectedVersion, sportsCenterId);
        Set<UserRole> expectedAnyaRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        Set<UserRole> expectedBorisRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.HEAD_ADMIN);
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(anyaId, "Anya1", expectedAnyaRoles),
                new AppUserResponse(borisId, "Boris", expectedBorisRoles));
        int pageNumber = 0, pageSize = 2;
        long expectedTotalElements = 2L;
        Page<AppUserResponse> expectedPage =
                new PageImpl<>(expectedAdmins, PageRequest.of(pageNumber, pageSize), expectedTotalElements);
        SportsCenterAdminsResponse expectedResponse = new SportsCenterAdminsResponse(expectedVersion, expectedPage);

        SportsCenterAdminsResponse actualResponse = assertDoesNotThrow(
                () -> sportsCenterService.getAdmins(sportsCenterId, pageNumber, pageSize, requestingUserId));

        assertEquals(expectedResponse, actualResponse);
    }

    private Long user(String username, UserRole... roles) {
        AppUserEntity user = new AppUserEntity(username, "encoded-password");
        for (UserRole role : roles) {
            user.addRole(role);
        }
        return appUserRepository.save(user).getId();
    }

    private UUID sportsCenter(String name, Long ownerId, Set<Long> adminIds) {
        SportsCenterEntity center = new SportsCenterEntity(name, moscowEntity(), "Lenina 1", "+79001234567");
        center.setOwnerId(ownerId);
        for (Long adminId : adminIds) {
            center.addAdmin(adminId);
        }
        return sportsCenterRepository.save(center).getId();
    }
}
