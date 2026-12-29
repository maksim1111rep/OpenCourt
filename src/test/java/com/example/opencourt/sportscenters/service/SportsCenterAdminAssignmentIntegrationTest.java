package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterAdminAssignmentIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @MockitoSpyBean
    private SportsCenterService sportsCenterService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    public void shouldPersistAssignmentAndIncrementCenterVersion() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1", UserRole.CENTER_CREATOR);
        Long existingAdminId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(existingAdminId));
        UUID otherCenterId = sportsCenter("Other Center", ownerId, Set.of(existingAdminId));
        long originalVersion = centerVersion(centerId), otherCenterVersion = centerVersion(otherCenterId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of(existingAdminId, assignedUserId);
        Set<Long> expectedOtherAdmins = Set.of(existingAdminId);

        assertDoesNotThrow(() -> sportsCenterService.assignAdmin(centerId, assignedUserId, originalVersion, ownerId));

        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
        assertFalse(jdbcTemplate.queryForObject(
                "SELECT approved FROM sports_center WHERE id = ?", Boolean.class, centerId));
        assertEquals(expectedOtherAdmins, adminIds(otherCenterId));
        assertEquals(otherCenterVersion, centerVersion(otherCenterId));
    }

    @Test
    public void shouldPreserveDataWhenAssignmentIsRepeatedWithCurrentVersion() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1");
        UUID centerId = sportsCenter("Center", ownerId, Set.of());
        long originalVersion = centerVersion(centerId);
        assertDoesNotThrow(() -> sportsCenterService.assignAdmin(centerId, assignedUserId, originalVersion, ownerId));
        long expectedCenterVersion = centerVersion(centerId), expectedUserVersion = userVersion(assignedUserId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of(assignedUserId);
        int expectedAssignmentCount = 1;

        assertDoesNotThrow(() -> sportsCenterService.assignAdmin(
                centerId, assignedUserId, expectedCenterVersion, ownerId));

        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(expectedAssignmentCount, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sports_center_admin WHERE sports_center_id = ? AND user_id = ?
                """, Integer.class, centerId, assignedUserId));
        assertEquals(expectedCenterVersion, centerVersion(centerId));
        assertEquals(expectedUserVersion, userVersion(assignedUserId));
    }

    @Test
    public void shouldRejectRepeatedAssignmentWhenVersionIsStale() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1");
        UUID centerId = sportsCenter("Center", ownerId, Set.of());
        long originalVersion = centerVersion(centerId);
        assertDoesNotThrow(() -> sportsCenterService.assignAdmin(centerId, assignedUserId, originalVersion, ownerId));
        long expectedCenterVersion = centerVersion(centerId), expectedUserVersion = userVersion(assignedUserId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of(assignedUserId);

        assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterService.assignAdmin(centerId, assignedUserId, originalVersion, ownerId));

        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(expectedCenterVersion, centerVersion(centerId));
        assertEquals(expectedUserVersion, userVersion(assignedUserId));
    }

    @Test
    public void shouldRollbackAssignmentWhenTransactionFails() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1", UserRole.CENTER_CREATOR);
        Long existingAdminId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(existingAdminId));
        long expectedCenterVersion = centerVersion(centerId), expectedUserVersion = userVersion(assignedUserId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR");
        Set<String> flushedRoles = Set.of("USER", "CENTER_CREATOR", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of(existingAdminId), flushedAdmins = Set.of(existingAdminId, assignedUserId);
        RuntimeException expectedException = new IllegalStateException("Assignment failed");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            entityManager.flush();
            assertEquals(flushedRoles, roles(assignedUserId));
            assertEquals(flushedAdmins, adminIds(centerId));
            assertTrue(centerVersion(centerId) > expectedCenterVersion);
            assertTrue(userVersion(assignedUserId) > expectedUserVersion);
            throw expectedException;
        }).when(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedCenterVersion, ownerId);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterService.assignAdmin(centerId, assignedUserId, expectedCenterVersion, ownerId));

        assertSame(expectedException, actualException);
        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(expectedCenterVersion, centerVersion(centerId));
        assertEquals(expectedUserVersion, userVersion(assignedUserId));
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

    private Set<String> roles(Long userId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
    }

    private Set<Long> adminIds(UUID centerId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, centerId));
    }

    private long userVersion(Long userId) {
        return jdbcTemplate.queryForObject("SELECT version FROM app_users WHERE id = ?", Long.class, userId);
    }

    private long centerVersion(UUID centerId) {
        return jdbcTemplate.queryForObject("SELECT version FROM sports_center WHERE id = ?", Long.class, centerId);
    }
}
