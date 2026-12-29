package com.example.opencourt.user.concurrency;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import com.example.opencourt.user.service.rolecleanup.CenterCreatorRoleCleanupStrategy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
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

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class UserRoleConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private UserRoleService userRoleService;

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @MockitoSpyBean
    private CenterCreatorRoleCleanupStrategy centerCreatorCleanupStrategy;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SportsCenterRepository sportsCenterRepository;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE app_users CASCADE");
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldPersistRoleOnlyOnceWhenSameRoleIsGrantedConcurrently(UserRole role) throws Exception {
        AppUserEntity user = new AppUserEntity("user1", "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        Long userId = appUserRepository.save(user).getId();
        Set<String> expectedRoles = new HashSet<>(Set.of("USER", "HEAD_ADMIN"));
        expectedRoles.add(role.name());

        CountDownLatch userLocked = new CountDownLatch(1), finishFirstGrant = new CountDownLatch(1);
        AtomicInteger firstPid = new AtomicInteger(), secondPid = new AtomicInteger();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                secondPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            }
            Object result = repositoryAnswer.answer(invocation);
            if (first) {
                firstPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                userLocked.countDown();
                assertTrue(finishFirstGrant.await(10, TimeUnit.SECONDS), "First grant was not released");
            }
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstGrant = executor.submit(() -> userRoleService.addRole(userId, role));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "First grant did not lock the user");
                Future<?> secondGrant = executor.submit(() -> userRoleService.addRole(userId, role));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(secondPid.get(), firstPid.get()));
                assertFalse(firstGrant.isDone());
                assertFalse(secondGrant.isDone());
                finishFirstGrant.countDown();

                assertDoesNotThrow(() -> firstGrant.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> secondGrant.get(5, TimeUnit.SECONDS));
            } finally {
                finishFirstGrant.countDown();
            }
        }

        List<String> savedRoles = jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId);
        assertEquals(expectedRoles, new HashSet<>(savedRoles));
        assertEquals(expectedRoles.size(), savedRoles.size());
    }

    @Test
    public void shouldPreserveBothNewAndExistingRolesWhenDifferentRolesAreGrantedConcurrently() throws Exception {
        AppUserEntity user = new AppUserEntity("user1", "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        Long userId = appUserRepository.save(user).getId();
        Set<String> expectedRoles = Set.of("USER", "HEAD_ADMIN", "CENTER_CREATOR", "CENTER_ADMIN");

        CountDownLatch userLocked = new CountDownLatch(1), finishFirstGrant = new CountDownLatch(1);
        AtomicInteger firstPid = new AtomicInteger(), secondPid = new AtomicInteger();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                secondPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            }
            Object result = repositoryAnswer.answer(invocation);
            if (first) {
                firstPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                userLocked.countDown();
                assertTrue(finishFirstGrant.await(10, TimeUnit.SECONDS), "First grant was not released");
            }
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstGrant = executor.submit(() -> userRoleService.addRole(userId, UserRole.CENTER_CREATOR));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "First grant did not lock the user");
                Future<?> secondGrant = executor.submit(() -> userRoleService.addRole(userId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(secondPid.get(), firstPid.get()));
                assertFalse(firstGrant.isDone());
                assertFalse(secondGrant.isDone());
                finishFirstGrant.countDown();

                assertDoesNotThrow(() -> firstGrant.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> secondGrant.get(5, TimeUnit.SECONDS));
            } finally {
                finishFirstGrant.countDown();
            }
        }

        List<String> savedRoles = jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId);
        assertEquals(expectedRoles, new HashSet<>(savedRoles));
        assertEquals(expectedRoles.size(), savedRoles.size());
    }

    @Test
    public void shouldPreserveBothCleanupResultsWhenDifferentRolesAreRevokedConcurrently() throws Exception {
        Long userId = user("user1", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", userId, Set.of(userId));
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();

        CountDownLatch userLocked = new CountDownLatch(1), finishFirstRevocation = new CountDownLatch(1);
        AtomicInteger firstPid = new AtomicInteger(), secondPid = new AtomicInteger();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                secondPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            }
            Object result = repositoryAnswer.answer(invocation);
            if (first) {
                firstPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                userLocked.countDown();
                assertTrue(finishFirstRevocation.await(10, TimeUnit.SECONDS), "First revocation was not released");
            }
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstRevocation = executor.submit(
                    () -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "First revocation did not lock the user");
                Future<?> secondRevocation = executor.submit(
                        () -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(secondPid.get(), firstPid.get()));
                assertFalse(firstRevocation.isDone());
                assertFalse(secondRevocation.isDone());
                finishFirstRevocation.countDown();

                assertDoesNotThrow(() -> firstRevocation.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> secondRevocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishFirstRevocation.countDown();
            }
        }

        assertEquals(expectedRoles, roles(userId));
        assertNull(ownerId(centerId));
        assertEquals(expectedAdmins, adminIds(centerId));
    }

    @Test
    public void shouldPreserveBothCleanupResultsWhenDifferentUsersShareCenter() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(adminId));
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();
        CountDownLatch centerLocked = new CountDownLatch(1), finishFirstRevocation = new CountDownLatch(1);
        AtomicInteger firstPid = new AtomicInteger(), secondPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            firstPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            centerLocked.countDown();
            assertTrue(finishFirstRevocation.await(10, TimeUnit.SECONDS), "First revocation was not released");
            return null;
        }).when(centerCreatorCleanupStrategy).cleanup(ownerId);
        doAnswer(invocation -> {
            secondPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(adminId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstRevocation = executor.submit(
                    () -> userRoleService.removeRole(ownerId, UserRole.CENTER_CREATOR));
            try {
                assertTrue(centerLocked.await(5, TimeUnit.SECONDS), "First revocation did not lock the center");
                Future<?> secondRevocation = executor.submit(
                        () -> userRoleService.removeRole(adminId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(secondPid.get(), firstPid.get()));
                assertFalse(firstRevocation.isDone());
                assertFalse(secondRevocation.isDone());
                finishFirstRevocation.countDown();

                assertDoesNotThrow(() -> firstRevocation.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> secondRevocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishFirstRevocation.countDown();
            }
        }

        assertEquals(expectedRoles, roles(ownerId));
        assertEquals(expectedRoles, roles(adminId));
        assertNull(ownerId(centerId));
        assertEquals(expectedAdmins, adminIds(centerId));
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

    private boolean isRequestBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_stat_activity
                    WHERE pid = ? AND ? = ANY(pg_blocking_pids(pid))
                )
                """, Boolean.class, waitingPid, blockingPid));
    }
}
