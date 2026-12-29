package com.example.opencourt.sportscenters.service.admins.removal;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.SportsCenterService;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterAdminRemovalIntegrationTest {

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
    public void shouldRemoveOnlyTargetAssignmentAndIncrementCenterVersion() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long targetId = user("admin1", UserRole.CENTER_ADMIN);
        Long otherAdminId = user("admin2", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(targetId, otherAdminId));
        UUID otherCenterId = sportsCenter("Other Center", ownerId, Set.of(targetId));
        long originalVersion = centerVersion(centerId), otherCenterVersion = centerVersion(otherCenterId);
        Set<Long> expectedAdmins = Set.of(otherAdminId), expectedOtherAdmins = Set.of(targetId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");

        assertDoesNotThrow(() -> sportsCenterService.removeAdmin(centerId, targetId, originalVersion, ownerId));

        assertEquals(expectedAdmins, adminIds(centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
        assertEquals(expectedRoles, roles(targetId));
        assertEquals(expectedOtherAdmins, adminIds(otherCenterId));
        assertEquals(otherCenterVersion, centerVersion(otherCenterId));
    }

    @Test
    public void shouldPreserveDataWhenTargetUserIsNotAssigned() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long targetId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of());
        long currentVersion = centerVersion(centerId);
        Set<Long> expectedAdmins = Set.of();
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");

        assertDoesNotThrow(() -> sportsCenterService.removeAdmin(centerId, targetId, currentVersion, ownerId));

        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(currentVersion, centerVersion(centerId));
        assertEquals(expectedRoles, roles(targetId));
    }

    @Test
    public void shouldRollbackRemovalWhenTransactionFails() {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long targetId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(targetId));
        long originalVersion = centerVersion(centerId);
        Set<Long> expectedAdmins = Set.of(targetId), flushedAdmins = Set.of();
        IllegalStateException expectedException = new IllegalStateException("Removal failed");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            entityManager.flush();
            assertEquals(flushedAdmins, adminIds(centerId));
            assertTrue(centerVersion(centerId) > originalVersion);
            throw expectedException;
        }).when(sportsCenterService).removeAdmin(centerId, targetId, originalVersion, ownerId);

        IllegalStateException actualException = assertThrows(IllegalStateException.class,
                () -> sportsCenterService.removeAdmin(centerId, targetId, originalVersion, ownerId));

        assertSame(expectedException, actualException);
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(originalVersion, centerVersion(centerId));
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

    private long centerVersion(UUID centerId) {
        return jdbcTemplate.queryForObject("SELECT version FROM sports_center WHERE id = ?", Long.class, centerId);
    }
}
