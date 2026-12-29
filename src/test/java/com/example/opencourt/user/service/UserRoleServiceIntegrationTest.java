package com.example.opencourt.user.service;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.rolecleanup.CenterCreatorRoleCleanupStrategy;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class UserRoleServiceIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private AppUserRepository appUserRepository;

    @MockitoSpyBean
    private CenterCreatorRoleCleanupStrategy centerCreatorCleanupStrategy;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE app_users CASCADE");
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CENTER_CREATOR", "CENTER_ADMIN"})
    public void shouldPersistNewRoleAndPreserveExistingRolesWhenRoleIsAdded(UserRole role) {
        AppUserEntity user = new AppUserEntity("user1", "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        Long userId = appUserRepository.save(user).getId();
        Set<String> expectedRoles = Set.of("USER", "HEAD_ADMIN", role.name());

        assertDoesNotThrow(() -> userRoleService.addRole(userId, role));

        List<String> savedRoles = jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId);
        assertEquals(expectedRoles, new HashSet<>(savedRoles));
        assertEquals(expectedRoles.size(), savedRoles.size());
    }

    @Test
    public void shouldRemoveCreatorRoleAndOwnershipWhilePreservingOtherData() {
        Long userId = user("user1", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Long otherUserId = user("user2", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of(userId, otherUserId), expectedOtherAdmins = Set.of(otherUserId);
        UUID centerId = sportsCenter("Center 1", userId, expectedAdmins);
        UUID otherCenterId = sportsCenter("Center 2", otherUserId, expectedOtherAdmins);
        long userVersionBefore = userVersion(userId), centerVersionBefore = centerVersion(centerId);
        long expectedOtherVersion = centerVersion(otherCenterId);

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        assertEquals(expectedRoles, roles(userId));
        assertNull(ownerId(centerId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(otherUserId, ownerId(otherCenterId));
        assertEquals(expectedOtherAdmins, adminIds(otherCenterId));
        assertEquals(expectedOtherVersion, centerVersion(otherCenterId));
        assertTrue(userVersion(userId) > userVersionBefore);
        assertTrue(centerVersion(centerId) > centerVersionBefore);
    }

    @Test
    public void shouldRemoveAdminRoleAndAssignmentWhilePreservingOtherData() {
        Long userId = user("user1", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Long otherUserId = user("user2", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR");
        Set<Long> expectedAdmins = Set.of(otherUserId);
        UUID centerId = sportsCenter("Center 1", userId, Set.of(userId, otherUserId));
        UUID otherCenterId = sportsCenter("Center 2", otherUserId, expectedAdmins);
        long userVersionBefore = userVersion(userId), centerVersionBefore = centerVersion(centerId);
        long expectedOtherVersion = centerVersion(otherCenterId);

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));

        assertEquals(expectedRoles, roles(userId));
        assertEquals(userId, ownerId(centerId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(otherUserId, ownerId(otherCenterId));
        assertEquals(expectedAdmins, adminIds(otherCenterId));
        assertEquals(expectedOtherVersion, centerVersion(otherCenterId));
        assertTrue(userVersion(userId) > userVersionBefore);
        assertTrue(centerVersion(centerId) > centerVersionBefore);
    }

    @Test
    public void shouldKeepOwnershipClearedWhenCreatorRoleIsRevokedAgainAndGrantedBack() {
        Long userId = user("user1", UserRole.CENTER_CREATOR);
        UUID centerId = sportsCenter("Center", userId, Set.of());
        Set<String> expectedRevokedRoles = Set.of("USER"), expectedGrantedRoles = Set.of("USER", "CENTER_CREATOR");

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));
        assertEquals(expectedRevokedRoles, roles(userId));
        assertNull(ownerId(centerId));
        long expectedUserVersion = userVersion(userId), expectedCenterVersion = centerVersion(centerId);

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        assertEquals(expectedRevokedRoles, roles(userId));
        assertNull(ownerId(centerId));
        assertEquals(expectedUserVersion, userVersion(userId));
        assertEquals(expectedCenterVersion, centerVersion(centerId));

        assertDoesNotThrow(() -> userRoleService.addRole(userId, UserRole.CENTER_CREATOR));

        assertEquals(expectedGrantedRoles, roles(userId));
        assertNull(ownerId(centerId));
    }

    @Test
    public void shouldKeepAssignmentClearedWhenAdminRoleIsRevokedAgainAndGrantedBack() {
        Long userId = user("user1", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", null, Set.of(userId));
        Set<String> expectedRevokedRoles = Set.of("USER"), expectedGrantedRoles = Set.of("USER", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of();

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));
        assertEquals(expectedRevokedRoles, roles(userId));
        assertEquals(expectedAdmins, adminIds(centerId));
        long expectedUserVersion = userVersion(userId), expectedCenterVersion = centerVersion(centerId);

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));

        assertEquals(expectedRevokedRoles, roles(userId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(expectedUserVersion, userVersion(userId));
        assertEquals(expectedCenterVersion, centerVersion(centerId));

        assertDoesNotThrow(() -> userRoleService.addRole(userId, UserRole.CENTER_ADMIN));

        assertEquals(expectedGrantedRoles, roles(userId));
        assertEquals(expectedAdmins, adminIds(centerId));
    }

    @Test
    public void shouldRollbackOwnershipWhenCleanupFails() {
        Long userId = user("user1", UserRole.CENTER_CREATOR);
        UUID centerId = sportsCenter("Center", userId, Set.of());
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR");
        long expectedUserVersion = userVersion(userId), expectedCenterVersion = centerVersion(centerId);
        RuntimeException expectedException = new IllegalStateException("Cleanup failed");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            entityManager.flush();
            assertNull(ownerId(centerId));
            throw expectedException;
        }).when(centerCreatorCleanupStrategy).cleanup(userId);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        assertSame(expectedException, actualException);
        assertEquals(expectedRoles, roles(userId));
        assertEquals(userId, ownerId(centerId));
        assertEquals(expectedUserVersion, userVersion(userId));
        assertEquals(expectedCenterVersion, centerVersion(centerId));
    }

    private Long user(String username, UserRole... roles) {
        AppUserEntity user = new AppUserEntity(username, "encoded-password");
        for (UserRole role : roles) {
            user.addRole(role);
        }
        return appUserRepository.save(user).getId();
    }

    private UUID sportsCenter(String name, Long ownerId, Set<Long> adminIds) {
        SportsCenterEntity sportsCenter = new SportsCenterEntity(name, moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);
        UUID centerId = sportsCenterRepository.save(sportsCenter).getId();
        for (Long adminId : adminIds) {
            jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                    centerId, adminId);
        }
        return centerId;
    }

    private Set<String> roles(Long userId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
    }

    private Long ownerId(UUID centerId) {
        return jdbcTemplate.queryForObject("SELECT owner_id FROM sports_center WHERE id = ?", Long.class, centerId);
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
