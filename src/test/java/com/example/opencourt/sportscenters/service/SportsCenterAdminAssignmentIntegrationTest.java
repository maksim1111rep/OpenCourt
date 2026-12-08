package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private SportsCenterApplier sportsCenterApplier;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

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

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    public void shouldWaitWhenAssignmentParticipantIsLocked(boolean lockRequestingUser) throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1");
        Long lockedUserId = lockRequestingUser ? ownerId : assignedUserId;
        UUID centerId = sportsCenter("Center", ownerId, Set.of());
        long originalVersion = centerVersion(centerId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");
        Set<Long> expectedAdmins = Set.of(assignedUserId);
        CountDownLatch userLocked = new CountDownLatch(1), releaseUser = new CountDownLatch(1);
        AtomicInteger blockingPid = new AtomicInteger(), assignmentPid = new AtomicInteger();
        AtomicBoolean centerLookupStarted = new AtomicBoolean();
        Answer<?> userRepositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        Answer<?> centerRepositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            assignmentPid.set(backendPid());
            return userRepositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(lockedUserId);
        doAnswer(invocation -> {
            centerLookupStarted.set(true);
            return centerRepositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForUpdate(centerId);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> holder = executor.submit(() -> transaction.executeWithoutResult(status -> {
                appUserRepository.findByIdForShare(lockedUserId).orElseThrow();
                blockingPid.set(backendPid());
                userLocked.countDown();
                awaitRelease(releaseUser);
            }));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "User was not locked");
                Future<?> assignment = executor.submit(
                        () -> sportsCenterService.assignAdmin(centerId, assignedUserId, originalVersion, ownerId));
                await()
                        .atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(assignmentPid.get(), blockingPid.get()));
                assertFalse(holder.isDone());
                assertFalse(assignment.isDone());
                assertFalse(centerLookupStarted.get());
                releaseUser.countDown();

                assertDoesNotThrow(() -> holder.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> assignment.get(5, TimeUnit.SECONDS));
            } finally {
                releaseUser.countDown();
            }
        }

        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
    }

    @Test
    public void shouldRejectStaleAssignmentWhenPatchCommitsFirst() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1");
        Long patchUserId = user("admin", UserRole.HEAD_ADMIN);
        SportsCenter center = sportsCenterWithSchedule(ownerId);
        String expectedName = "Updated Center";
        SportsCenter patchPlan = new SportsCenter(center.id(), center.version(), false, ownerId,
                expectedName, "Moscow", "Lenina 1", center.weekSchedule(), "+79001234567", List.of());
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();
        long expectedUserVersion = userVersion(assignedUserId);
        CountDownLatch patchLocked = new CountDownLatch(1), finishPatch = new CountDownLatch(1);
        AtomicInteger patchPid = new AtomicInteger(), assignmentPid = new AtomicInteger();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                assignmentPid.set(backendPid());
            }
            Object result = repositoryAnswer.answer(invocation);
            if (first) {
                patchPid.set(backendPid());
                patchLocked.countDown();
                awaitRelease(finishPatch);
            }
            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(center.id());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), patchPlan, patchUserId));
            try {
                assertTrue(patchLocked.await(5, TimeUnit.SECONDS), "Patch did not lock the center");
                Future<?> assignment = executor.submit(
                        () -> sportsCenterService.assignAdmin(center.id(), assignedUserId, center.version(), ownerId));
                await()
                        .atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(assignmentPid.get(), patchPid.get()));
                assertFalse(patch.isDone());
                assertFalse(assignment.isDone());
                finishPatch.countDown();

                assertDoesNotThrow(() -> patch.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> assignment.get(5, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause(),
                        () -> failure.getCause().toString());
            } finally {
                finishPatch.countDown();
            }
        }

        assertEquals(expectedName, jdbcTemplate.queryForObject(
                "SELECT name FROM sports_center WHERE id = ?", String.class, center.id()));
        assertTrue(centerVersion(center.id()) > center.version());
        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(center.id()));
        assertEquals(expectedUserVersion, userVersion(assignedUserId));
    }

    @Test
    public void shouldRemoveAssignmentWhenRoleRevocationRunsAfterAssignment() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long assignedUserId = user("user1", UserRole.CENTER_CREATOR);
        Long existingAdminId = user("admin", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(existingAdminId));
        long originalVersion = centerVersion(centerId);
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR");
        Set<Long> expectedAdmins = Set.of(existingAdminId);
        CountDownLatch assignmentLocked = new CountDownLatch(1), finishAssignment = new CountDownLatch(1);
        AtomicInteger assignmentPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        AtomicBoolean firstUserLock = new AtomicBoolean(true);
        Answer<?> userRepositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        Answer<?> centerRepositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            if (!firstUserLock.compareAndSet(true, false)) {
                revocationPid.set(backendPid());
            }
            return userRepositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(assignedUserId);
        doAnswer(invocation -> {
            Object result = centerRepositoryAnswer.answer(invocation);
            assignmentPid.set(backendPid());
            assignmentLocked.countDown();
            awaitRelease(finishAssignment);
            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(centerId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> assignment = executor.submit(
                    () -> sportsCenterService.assignAdmin(centerId, assignedUserId, originalVersion, ownerId));
            try {
                assertTrue(assignmentLocked.await(5, TimeUnit.SECONDS), "Assignment did not lock the center");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(assignedUserId, UserRole.CENTER_ADMIN));
                await()
                        .atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(revocationPid.get(), assignmentPid.get()));
                assertFalse(assignment.isDone());
                assertFalse(revocation.isDone());
                finishAssignment.countDown();

                assertDoesNotThrow(() -> assignment.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishAssignment.countDown();
            }
        }

        assertEquals(expectedRoles, roles(assignedUserId));
        assertEquals(expectedAdmins, adminIds(centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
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

    private SportsCenter sportsCenterWithSchedule(Long ownerId) {
        SportsCenterEntity center = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        center.setOwnerId(ownerId);
        for (DayOfWeek day : DayOfWeek.values()) {
            center.addDaySchedule(new DayScheduleEntity(center, day, DayType.DAY_OFF));
        }
        sportsCenterRepository.save(center);
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>();
        for (DayScheduleEntity day : center.getWeekSchedule()) {
            schedule.put(day.getDayOfWeek(), new DayScheduleDayOff(day.getId()));
        }
        return new SportsCenter(center.getId(), center.getVersion(), false, ownerId,
                "Center", "Moscow", "Lenina 1", new WeekSchedule(schedule), "+79001234567", List.of());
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
}
