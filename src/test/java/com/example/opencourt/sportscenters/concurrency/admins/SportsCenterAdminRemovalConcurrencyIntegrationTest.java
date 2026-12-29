package com.example.opencourt.sportscenters.concurrency.admins;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterAdminRemovalConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private SportsCenterService sportsCenterService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    void shouldRejectStaleRemovalWhenAssignmentCommitsFirst() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long headAdminId = user("headAdmin", UserRole.HEAD_ADMIN);
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        Long newAdminId = user("user1");
        UUID centerId = sportsCenter("Center", ownerId, Set.of(adminId));
        long originalVersion = centerVersion(centerId);
        Set<Long> expectedAdmins = Set.of(adminId, newAdminId);

        ExecutionException failure = assertThrows(ExecutionException.class, () -> runWithFirstCommit(
                () -> sportsCenterService.assignAdmin(centerId, newAdminId, originalVersion, ownerId),
                () -> sportsCenterService.removeAdmin(centerId, adminId, originalVersion, headAdminId)));

        assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
        assertEquals(expectedAdmins, adminIds(centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
    }

    @Test
    void shouldRejectRemovalWhenCreatorRevocationCommitsFirst() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(adminId));
        long originalVersion = centerVersion(centerId);
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of(adminId);

        ExecutionException failure = assertThrows(ExecutionException.class, () -> runWithFirstCommit(
                () -> userRoleService.removeRole(ownerId, UserRole.CENTER_CREATOR),
                () -> sportsCenterService.removeAdmin(centerId, adminId, originalVersion, ownerId)));

        assertInstanceOf(AccessDeniedException.class, failure.getCause());
        assertEquals(expectedRoles, roles(ownerId));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, centerId));
        assertEquals(expectedAdmins, adminIds(centerId));
    }

    @Test
    void shouldClearRemainingAssignmentsWhenRemovalCommitsBeforeRoleRevocation() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(adminId));
        UUID otherCenterId = sportsCenter("Other Center", ownerId, Set.of(adminId));
        long originalVersion = centerVersion(centerId), otherVersion = centerVersion(otherCenterId);
        AtomicLong removalVersion = new AtomicLong();
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();

        assertDoesNotThrow(() -> runWithFirstCommit(() -> {
            sportsCenterService.removeAdmin(centerId, adminId, originalVersion, ownerId);
            entityManager.flush();
            removalVersion.set(centerVersion(centerId));
            assertEquals(expectedAdmins, adminIds(centerId));
            assertEquals(otherVersion, centerVersion(otherCenterId));
        }, () -> userRoleService.removeRole(adminId, UserRole.CENTER_ADMIN)));

        assertEquals(expectedRoles, roles(adminId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertEquals(expectedAdmins, adminIds(otherCenterId));
        assertTrue(removalVersion.get() > originalVersion);
        assertEquals(removalVersion.get(), centerVersion(centerId));
        assertTrue(centerVersion(otherCenterId) > otherVersion);
    }

    private void runWithFirstCommit(Runnable firstOperation, Runnable secondOperation) throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch firstReady = new CountDownLatch(1), releaseFirst = new CountDownLatch(1);
        AtomicInteger firstPid = new AtomicInteger(), secondPid = new AtomicInteger();

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> first = executor.submit(() -> transaction.executeWithoutResult(status -> {
                firstOperation.run();
                firstPid.set(backendPid());
                firstReady.countDown();
                awaitRelease(releaseFirst);
            }));
            try {
                assertTrue(firstReady.await(5, TimeUnit.SECONDS), "First operation did not complete");
                Future<?> second = executor.submit(() -> transaction.executeWithoutResult(status -> {
                    secondPid.set(backendPid());
                    secondOperation.run();
                }));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(secondPid.get(), firstPid.get()));
                releaseFirst.countDown();
                assertDoesNotThrow(() -> first.get(5, TimeUnit.SECONDS));
                second.get(5, TimeUnit.SECONDS);
            } finally {
                releaseFirst.countDown();
            }
        }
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

    private int backendPid() {
        return jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private boolean isBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, blockingPid, waitingPid));
    }

    private void awaitRelease(CountDownLatch release) {
        try {
            assertTrue(release.await(10, TimeUnit.SECONDS), "Transaction was not released");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Transaction wait was interrupted", exception);
        }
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
