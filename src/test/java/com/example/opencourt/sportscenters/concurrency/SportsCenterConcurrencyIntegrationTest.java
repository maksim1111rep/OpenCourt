package com.example.opencourt.sportscenters.concurrency;

import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.service.creation.SportsCenterCreationTransaction;
import com.example.opencourt.sportscenters.service.deletion.SportsCenterDeletionTransaction;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    private Long userId;

    private Long creatorId;

    @Autowired
    private SportsCenterService sportsCenterService;

    @Autowired
    private SportsCenterCreationTransaction sportsCenterCreationTransaction;

    @Autowired
    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private AdminSportsCenterService adminSportsCenterService;

    @Autowired
    private SportsCenterApplier sportsCenterApplier;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @MockitoSpyBean
    private SportsCenterMapper sportsCenterMapper;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoBean
    private StorageService storageService;

    @BeforeEach
    void setUpUser() {
        AppUserEntity user = new AppUserEntity("admin-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        userId = appUserRepository.save(user).getId();
        creatorId = user("user15", UserRole.CENTER_CREATOR);
    }

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    public void shouldBlockPatchWhileGetMapsSportsCenter() throws Exception {
        SportsCenterEntity sportsCenter = createSportsCenterWithPhotos("reading-photo1.jpg", "reading-photo2.png");
        sportsCenter.approve();
        sportsCenter = sportsCenterRepository.save(sportsCenter);
        UUID sportsCenterId = sportsCenter.getId();
        Long originalVersion = sportsCenter.getVersion();
        String originalName = "Center", updatedName = "Updated Center";
        LocalTime expectedStart = LocalTime.of(9, 0), expectedEnd = LocalTime.of(18, 0);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(updatedName);
        request.setWeekSchedule(List.of(new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, List.of())));
        CountDownLatch mappingStarted = new CountDownLatch(1), releaseMapping = new CountDownLatch(1);
        AtomicBoolean pauseMapping = new AtomicBoolean(true);
        AtomicInteger readingPid = new AtomicInteger(), updatingPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            SportsCenterEntity entity = invocation.getArgument(0);
            if (entity.getId().equals(sportsCenterId) && pauseMapping.compareAndSet(true, false)) {
                readingPid.set(backendPid());
                mappingStarted.countDown();
                awaitRelease(releaseMapping);
            }
            return invocation.callRealMethod();
        }).when(sportsCenterMapper).toModel(any(SportsCenterEntity.class));
        doAnswer(invocation -> {
            updatingPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForUpdate(sportsCenterId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Optional<SportsCenter>> reading = executor.submit(() -> sportsCenterService.get(sportsCenterId));
            try {
                assertTrue(mappingStarted.await(5, TimeUnit.SECONDS), "Sports center mapping did not start");
                Future<SportsCenter> updating = executor.submit(() -> sportsCenterService.patch(
                        sportsCenterId, request, new LinkedMultiValueMap<>(), originalVersion, userId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(updatingPid.get(), readingPid.get()));
                assertFalse(reading.isDone());
                assertFalse(updating.isDone());
                releaseMapping.countDown();

                SportsCenter result = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS)).orElseThrow();
                assertEquals(originalName, result.name());
                assertEquals(originalVersion, result.version());
                DaySchedule monday = result.weekSchedule().schedule().get(DayOfWeek.MONDAY);
                assertInstanceOf(DayScheduleWorkDay.class, monday);
                assertEquals(1, monday.ranges().size());
                assertEquals(expectedStart, monday.ranges().getFirst().startTime());
                assertEquals(expectedEnd, monday.ranges().getFirst().endTime());
                assertDoesNotThrow(() -> updating.get(5, TimeUnit.SECONDS));
            } finally {
                releaseMapping.countDown();
            }
        }

        Long expectedVersion = jdbcTemplate.queryForObject(
                "SELECT version FROM sports_center WHERE id = ?", Long.class, sportsCenterId);
        SportsCenter updatedCenter = assertDoesNotThrow(() -> sportsCenterService.get(sportsCenterId)).orElseThrow();
        assertEquals(updatedName, updatedCenter.name());
        assertEquals(expectedVersion, updatedCenter.version());
        assertTrue(updatedCenter.version() > originalVersion);
        DaySchedule updatedMonday = updatedCenter.weekSchedule().schedule().get(DayOfWeek.MONDAY);
        assertInstanceOf(DayScheduleDayOff.class, updatedMonday);
        assertTrue(updatedMonday.ranges().isEmpty());
    }

    @Test
    public void shouldReturnUpdatedSportsCenterWhenGetWaitsForPatchCommit() throws Exception {
        SportsCenterEntity sportsCenter = createSportsCenterWithPhotos("updated-photo1.jpg", "updated-photo2.png");
        sportsCenter.approve();
        sportsCenter = sportsCenterRepository.save(sportsCenter);
        UUID sportsCenterId = sportsCenter.getId();
        Long originalVersion = sportsCenter.getVersion();
        String expectedName = "Updated Center";
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(expectedName);
        request.setWeekSchedule(List.of(new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.DAY_OFF, List.of())));
        CountDownLatch updateApplied = new CountDownLatch(1), releaseUpdate = new CountDownLatch(1);
        AtomicInteger updatingPid = new AtomicInteger(), readingPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            readingPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdAndApprovedTrueForShare(sportsCenterId);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> updating = executor.submit(() -> transaction.executeWithoutResult(status -> {
                updatingPid.set(backendPid());
                assertDoesNotThrow(() -> sportsCenterService.patch(
                        sportsCenterId, request, new LinkedMultiValueMap<>(), originalVersion, userId));
                updateApplied.countDown();
                awaitRelease(releaseUpdate);
            }));
            try {
                assertTrue(updateApplied.await(5, TimeUnit.SECONDS), "Sports center update was not applied");
                Future<Optional<SportsCenter>> reading = executor.submit(() -> sportsCenterService.get(sportsCenterId));
                await()
                        .atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(readingPid.get(), updatingPid.get()));
                assertFalse(updating.isDone());
                assertFalse(reading.isDone());
                releaseUpdate.countDown();

                assertDoesNotThrow(() -> updating.get(5, TimeUnit.SECONDS));
                SportsCenter result = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS)).orElseThrow();
                Long expectedVersion = jdbcTemplate.queryForObject(
                        "SELECT version FROM sports_center WHERE id = ?", Long.class, sportsCenterId);
                assertEquals(expectedName, result.name());
                assertEquals(expectedVersion, result.version());
                assertTrue(result.version() > originalVersion);
                DaySchedule monday = result.weekSchedule().schedule().get(DayOfWeek.MONDAY);
                assertInstanceOf(DayScheduleDayOff.class, monday);
                assertTrue(monday.ranges().isEmpty());
            } finally {
                releaseUpdate.countDown();
            }
        }
    }

    @Test
    public void shouldRejectStalePatchWhenApprovalCommitsFirst() throws Exception {
        Long userId = headAdmin();
        SportsCenter center = sportsCenter(userId, false);
        SportsCenter patchPlan = new SportsCenter(center.id(), center.version(), false, userId,
                "Updated Center", "Moscow", "Lenina 1", center.weekSchedule(), "+79001234567", List.of());
        CenterState expectedState = new CenterState(center.version() + 1, true, userId,
                "Center", "Moscow", "Lenina 1", "+79001234567");
        CountDownLatch approvalLocked = new CountDownLatch(1), finishApproval = new CountDownLatch(1);
        AtomicInteger approvalPid = new AtomicInteger(), patchPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                patchPid.set(backendPid());
            }
            Object result = repositoryAnswer.answer(invocation);
            if (first) {
                approvalPid.set(backendPid());
                approvalLocked.countDown();
                assertTrue(finishApproval.await(10, TimeUnit.SECONDS), "Approval was not released");
            }
            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(center.id());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> approval = executor.submit(
                    () -> adminSportsCenterService.approve(center.id(), center.version(), userId));
            try {
                assertTrue(approvalLocked.await(5, TimeUnit.SECONDS), "Approval did not acquire the lock");
                Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), patchPlan, userId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(patchPid.get(), approvalPid.get()));
                assertFalse(approval.isDone());
                assertFalse(patch.isDone());
                finishApproval.countDown();

                assertDoesNotThrow(() -> approval.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> patch.get(5, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
            } finally {
                finishApproval.countDown();
            }
        }

        assertEquals(expectedState, centerState(center.id()));
    }

    @Test
    public void shouldRejectStaleApprovalWhenPatchCommitsFirst() throws Exception {
        Long userId = headAdmin();
        SportsCenter center = sportsCenter(userId, false);
        String expectedName = "Updated Center";
        SportsCenter patchPlan = new SportsCenter(center.id(), center.version(), false, userId,
                expectedName, "Moscow", "Lenina 1", center.weekSchedule(), "+79001234567", List.of());
        CountDownLatch patchLocked = new CountDownLatch(1), finishPatch = new CountDownLatch(1);
        AtomicInteger patchPid = new AtomicInteger(), approvalPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                approvalPid.set(backendPid());
            }
            Object result = repositoryAnswer.answer(invocation);
            if (first) {
                patchPid.set(backendPid());
                patchLocked.countDown();
                assertTrue(finishPatch.await(10, TimeUnit.SECONDS), "Patch was not released");
            }
            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(center.id());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), patchPlan, userId));
            try {
                assertTrue(patchLocked.await(5, TimeUnit.SECONDS), "Patch did not acquire the lock");
                Future<?> approval = executor.submit(
                        () -> adminSportsCenterService.approve(center.id(), center.version(), userId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(approvalPid.get(), patchPid.get()));
                assertFalse(patch.isDone());
                assertFalse(approval.isDone());
                finishPatch.countDown();

                assertDoesNotThrow(() -> patch.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> approval.get(5, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
            } finally {
                finishPatch.countDown();
            }
        }

        CenterState result = centerState(center.id());
        assertEquals(expectedName, result.name());
        assertFalse(result.approved());
        assertTrue(result.version() > center.version());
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
        SportsCenter center = sportsCenter(ownerId, false);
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

    @Test
    public void shouldClearNewOwnershipWhenCreationCompletesBeforeRevocation() throws Exception {
        SportsCenter sportsCenter = sportsCenter("Center");
        Set<String> expectedRoles = Set.of("USER");
        Integer expectedCenterCount = 1;
        CountDownLatch userLocked = new CountDownLatch(1);
        CountDownLatch finishCreation = new CountDownLatch(1);
        AtomicInteger creationPid = new AtomicInteger();
        AtomicInteger revocationPid = new AtomicInteger();
        Answer<?> originalAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            creationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishCreation.await(10, TimeUnit.SECONDS), "Creation was not released");
            return result;
        }).when(appUserRepository).findByIdForShare(creatorId);
        doAnswer(invocation -> {
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return originalAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(creatorId);

        SportsCenter savedSportsCenter;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<SportsCenter> creation = executor.submit(() -> sportsCenterCreationTransaction.create(sportsCenter));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "Creation did not lock the user");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(revocationPid.get(), creationPid.get()));
                assertFalse(creation.isDone());
                assertFalse(revocation.isDone());
                finishCreation.countDown();

                savedSportsCenter = assertDoesNotThrow(() -> creation.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishCreation.countDown();
            }
        }

        Integer centerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sports_center WHERE id = ?", Integer.class, savedSportsCenter.id());
        Long ownerId = jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, savedSportsCenter.id());
        Set<String> savedRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, creatorId));
        assertEquals(expectedCenterCount, centerCount);
        assertNull(ownerId);
        assertEquals(expectedRoles, savedRoles);
    }

    @Test
    public void shouldRejectCreationWhenRevocationCommitsBeforeCreationTransaction() throws Exception {
        String name = "Center";
        SportsCenter sportsCenter = sportsCenter(name);
        Set<String> expectedRoles = Set.of("USER");
        Integer expectedCenterCount = 0;
        CountDownLatch userLocked = new CountDownLatch(1);
        CountDownLatch finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger();
        AtomicInteger creationPid = new AtomicInteger();
        Answer<?> originalAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Revocation was not released");
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(creatorId);
        doAnswer(invocation -> {
            creationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return originalAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(creatorId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(
                    () -> userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "Revocation did not lock the user");
                Future<SportsCenter> creation = executor.submit(
                        () -> sportsCenterCreationTransaction.create(sportsCenter));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(creationPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(creation.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                ExecutionException exception = assertThrows(ExecutionException.class,
                        () -> creation.get(5, TimeUnit.SECONDS));
                assertInstanceOf(AccessDeniedException.class, exception.getCause());
            } finally {
                finishRevocation.countDown();
            }
        }

        Integer centerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sports_center WHERE name = ?", Integer.class, name);
        Set<String> savedRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, creatorId));
        assertEquals(expectedCenterCount, centerCount);
        assertEquals(expectedRoles, savedRoles);
    }

    @Test
    public void shouldDeleteCenterBeforeModification() throws Exception {
        String name = "Center", city = "Moscow", address = "Lenina 1", phone = "+79001234567";
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity(name, city, address, phone);
        CourtEntity courtEntity = new CourtEntity();
        UUID id = sportsCenterRepository.save(sportsCenterEntity).getId();
        Long expectedVersion = sportsCenterEntity.getVersion();

        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch finishTransaction = new CountDownLatch(1);
        AtomicInteger blockingPid = new AtomicInteger();

        Answer<?> originalAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            int pid = ((Number) entityManager
                    .createNativeQuery("SELECT pg_backend_pid()")
                    .getSingleResult()).intValue();
            blockingPid.set(pid);
            lockAcquired.countDown();

            if (!finishTransaction.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timeout");
            }

            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(id);

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            // T1
            Future<?> future = executorService.submit(
                    () -> sportsCenterDeletionTransaction.delete(id, expectedVersion, userId));
            assertTrue(lockAcquired.await(5, TimeUnit.SECONDS));

            // T2
            Future<?> updateFuture = executorService.submit(() -> {
                Optional<SportsCenterEntity> optionalUpdatedSportsCenterEntity =
                        sportsCenterRepository.findByIdForUpdate(id);
                if (optionalUpdatedSportsCenterEntity.isPresent()) {
                    SportsCenterEntity updatedSportsCenterEntity = optionalUpdatedSportsCenterEntity.get();
                    updatedSportsCenterEntity.addCourt(courtEntity);
                    sportsCenterRepository.save(updatedSportsCenterEntity);
                }
            });

            await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(blockingPid.get()));
            assertFalse(future.isDone());
            assertFalse(updateFuture.isDone());

            // разрешаю продолжить сервис
            finishTransaction.countDown();

            // T1 завершается
            future.get(5, TimeUnit.SECONDS);

            // T2 завершается
            updateFuture.get(5, TimeUnit.SECONDS);

            assertFalse(sportsCenterRepository.existsById(id));
        } finally {
            finishTransaction.countDown();
            executorService.shutdown();

            if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        }
    }

    @Test
    public void shouldCompleteDeletionBeforeRevocationWhenDeletionLocksUserFirst() throws Exception {
        String imageKey = "photo-" + UUID.randomUUID() + ".jpg";
        SportsCenterEntity sportsCenter = sportsCenterOwnedByCreator(imageKey);
        UUID sportsCenterId = sportsCenter.getId();
        Long creatorId = sportsCenter.getOwnerId();
        Long expectedVersion = sportsCenter.getVersion();
        Set<String> expectedRoles = Set.of("USER");
        CountDownLatch userLocked = new CountDownLatch(1);
        CountDownLatch finishDeletion = new CountDownLatch(1);
        AtomicInteger deletionPid = new AtomicInteger();
        AtomicInteger revocationPid = new AtomicInteger();
        Answer<?> originalAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            deletionPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishDeletion.await(10, TimeUnit.SECONDS), "Deletion was not released");
            return result;
        }).when(appUserRepository).findByIdForShare(creatorId);
        doAnswer(invocation -> {
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return originalAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(creatorId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> deletion = executor.submit(
                    () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, creatorId));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "Deletion did not lock the user");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(revocationPid.get(), deletionPid.get()));
                assertFalse(deletion.isDone());
                assertFalse(revocation.isDone());
                finishDeletion.countDown();

                assertDoesNotThrow(() -> deletion.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishDeletion.countDown();
            }
        }

        assertFalse(sportsCenterRepository.existsById(sportsCenterId));
        Set<String> savedRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, creatorId));
        assertEquals(expectedRoles, savedRoles);
    }

    @Test
    public void shouldRejectDeletionWhenCreatorRevocationCommitsFirst() throws Exception {
        String imageKey = "photo-" + UUID.randomUUID() + ".jpg";
        SportsCenterEntity sportsCenter = sportsCenterOwnedByCreator(imageKey);
        UUID sportsCenterId = sportsCenter.getId();
        Long creatorId = sportsCenter.getOwnerId();
        Long expectedVersion = sportsCenter.getVersion();
        Set<String> expectedRoles = Set.of("USER");
        Integer expectedCenterCount = 1;
        Integer expectedPendingDeletionCount = 0;
        CountDownLatch userLocked = new CountDownLatch(1);
        CountDownLatch finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger();
        AtomicInteger deletionPid = new AtomicInteger();
        Answer<?> originalAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Revocation was not released");
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(creatorId);
        doAnswer(invocation -> {
            deletionPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return originalAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(creatorId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(
                    () -> userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "Revocation did not lock the user");
                Future<?> deletion = executor.submit(
                        () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, creatorId));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(deletionPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(deletion.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                ExecutionException exception = assertThrows(ExecutionException.class,
                        () -> deletion.get(5, TimeUnit.SECONDS));
                assertInstanceOf(AccessDeniedException.class, exception.getCause());
            } finally {
                finishRevocation.countDown();
            }
        }

        Integer savedCenterCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sports_center WHERE id = ?", Integer.class, sportsCenterId);
        Integer pendingDeletionCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pending_image_deletion WHERE image_key = ?", Integer.class, imageKey);
        Set<String> savedRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, creatorId));
        assertEquals(expectedCenterCount, savedCenterCount);
        assertEquals(expectedPendingDeletionCount, pendingDeletionCount);
        assertEquals(expectedRoles, savedRoles);
    }

    private int backendPid() {
        return jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private boolean isBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, blockingPid, waitingPid));
    }

    private boolean isBlockedBy(int blockingPid) {

        Boolean blocked = jdbcTemplate.queryForObject(
                """
                        SELECT EXISTS (
                            SELECT 1
                            FROM pg_stat_activity a
                            WHERE a.pid <> ?
                              AND ? = ANY(pg_blocking_pids(a.pid))
                        )
                        """,
                Boolean.class,
                blockingPid,
                blockingPid
        );

        return Boolean.TRUE.equals(blocked);
    }

    private void awaitRelease(CountDownLatch release) {
        try {
            assertTrue(release.await(10, TimeUnit.SECONDS), "Transaction was not released");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Transaction wait was interrupted", exception);
        }
    }

    private SportsCenterEntity sportsCenterOwnedByCreator(String imageKey) {
        AppUserEntity creator = new AppUserEntity("creator-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        creator.addRole(UserRole.CENTER_CREATOR);
        Long creatorId = appUserRepository.save(creator).getId();
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        sportsCenter.setOwnerId(creatorId);
        CourtEntity court = new CourtEntity(sportsCenter, "Court", (short) 1, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, (short) 305, CourtMarking.PARTIAL);
        PhotoEntity photo = new PhotoEntity(court, imageKey, "image/jpeg", 1_024L, (short) 1);
        court.addPhoto(photo);
        sportsCenter.addCourt(court);
        return sportsCenterRepository.save(sportsCenter);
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

    private SportsCenter sportsCenter(String name) {
        WeekSchedule weekSchedule = new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(null),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(null),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(null)));
        return new SportsCenter(null, null, false, creatorId, name, "Moscow", "Lenina 1", weekSchedule,
                "+79001234567", List.of());
    }

    private Long headAdmin() {
        AppUserEntity user = new AppUserEntity("admin", "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        return appUserRepository.save(user).getId();
    }

    private SportsCenter sportsCenter(Long ownerId, boolean approved) {
        SportsCenterEntity center = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        center.setOwnerId(ownerId);
        if (approved) {
            center.approve();
        }
        for (DayOfWeek day : DayOfWeek.values()) {
            center.addDaySchedule(new DayScheduleEntity(center, day, DayType.DAY_OFF));
        }
        sportsCenterRepository.save(center);
        Map<DayOfWeek, DaySchedule> schedule = new HashMap<>();
        for (DayScheduleEntity day : center.getWeekSchedule()) {
            schedule.put(day.getDayOfWeek(), new DayScheduleDayOff(day.getId()));
        }
        return new SportsCenter(center.getId(), center.getVersion(), approved, ownerId,
                "Center", "Moscow", "Lenina 1", new WeekSchedule(schedule), "+79001234567", List.of());
    }

    private CenterState centerState(UUID centerId) {
        return jdbcTemplate.queryForObject("""
                SELECT version, approved, owner_id, name, city, address, phone
                FROM sports_center WHERE id = ?
                """, (row, rowNumber) -> new CenterState(row.getLong("version"), row.getBoolean("approved"),
                row.getLong("owner_id"), row.getString("name"), row.getString("city"),
                row.getString("address"), row.getString("phone")), centerId);
    }

    private SportsCenterEntity createSportsCenterWithPhotos(String imageKey1, String imageKey2) {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            DayType dayType = dayOfWeek == DayOfWeek.MONDAY ? DayType.WORK_DAY : DayType.DAY_OFF;
            DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(sportsCenterEntity, dayOfWeek, dayType);
            if (dayType == DayType.WORK_DAY) {
                TimeRangeEntity timeRangeEntity = new TimeRangeEntity(
                        dayScheduleEntity, LocalTime.of(9, 0), LocalTime.of(18, 0));
                dayScheduleEntity.addTimeRange(timeRangeEntity);
            }
            sportsCenterEntity.addDaySchedule(dayScheduleEntity);
        }
        CourtEntity courtEntity = new CourtEntity(sportsCenterEntity, "Court", (short) 1,
                CourtType.INDOOR, CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true,
                (short) 305, CourtMarking.BASKETBALL_ONLY);
        PhotoEntity photoEntity1 = new PhotoEntity(courtEntity, imageKey1, "image/jpeg", 1_024L, (short) 1);
        PhotoEntity photoEntity2 = new PhotoEntity(courtEntity, imageKey2, "image/png", 2_048L, (short) 2);
        courtEntity.addPhoto(photoEntity1);
        courtEntity.addPhoto(photoEntity2);
        sportsCenterEntity.addCourt(courtEntity);
        return sportsCenterRepository.save(sportsCenterEntity);
    }

    private record CenterState(long version, boolean approved, Long ownerId, String name,
                               String city, String address, String phone) {}
}
