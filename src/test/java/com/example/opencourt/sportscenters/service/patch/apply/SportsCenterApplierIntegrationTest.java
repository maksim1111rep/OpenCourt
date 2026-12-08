package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.deletion.SportsCenterDeletionTransaction;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class SportsCenterApplierIntegrationTest {

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    private Long userId;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private SportsCenterApplier sportsCenterApplier;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoSpyBean
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    @MockitoSpyBean
    private SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer;

    @BeforeEach
    void setUpUser() {
        AppUserEntity user = new AppUserEntity("admin-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        userId = appUserRepository.save(user).getId();
    }

    @Test
    void shouldCommitSynchronizedChangesVersionAndDeletionTasks() {
        PersistedSportsCenter fixture = persistSportsCenter();
        String updatedSportsCenterName = "Updated Center";
        String removedImageKey = fixture.removedPhotoFirstCourt().imageKey();
        List<String> expectedDeletedImageKeys = List.of(removedImageKey);
        Court updatedFirstCourt = court(fixture.firstCourtId(), "Court 1", (short) 1,
                List.of(photo(fixture.firstPhoto(), (short) 1), photo(fixture.secondPhoto(), (short) 2)));
        SportsCenter plan = plan(fixture, updatedSportsCenterName,
                List.of(updatedFirstCourt, originalSecondCourt(fixture)), false);

        SportsCenterApplyResult result = assertDoesNotThrow(
                () -> sportsCenterApplier.apply(fixture.id(), plan, userId));

        assertEquals(expectedDeletedImageKeys, result.deletedImageKeys());
        assertEquals(fixture.id(), result.sportsCenter().id());
        assertEquals(updatedSportsCenterName, result.sportsCenter().name());
        assertEquals(currentVersion(fixture.id()), result.sportsCenter().version());
        assertEquals(updatedSportsCenterName, centerName(fixture.id()));
        assertFalse(photoExists(fixture.removedPhotoFirstCourt().id()));
        assertEquals(1, pendingDeletionCount(removedImageKey));
        assertTrue(currentVersion(fixture.id()) > fixture.version());
    }

    @Test
    void shouldApplyPositionSwapsAndScheduleReplacementUsingDeferredConstraints() {
        PersistedSportsCenter fixture = persistSportsCenter();
        Court firstCourt = court(fixture.firstCourtId(), "Court 1", (short) 2,
                List.of(photo(fixture.firstPhoto(), (short) 2), photo(fixture.secondPhoto(), (short) 1),
                        photo(fixture.removedPhotoFirstCourt(), (short) 3)));
        Court secondCourt = secondCourt(fixture, (short) 1);
        SportsCenter plan = plan(fixture, "Center", List.of(firstCourt, secondCourt), true);

        SportsCenterApplyResult result = assertDoesNotThrow(
                () -> sportsCenterApplier.apply(fixture.id(), plan, userId));

        assertEquals(List.of(), result.deletedImageKeys());
        assertEquals(2, courtPosition(fixture.firstCourtId()));
        assertEquals(1, courtPosition(fixture.secondCourtId()));
        assertEquals(2, photoPosition(fixture.firstPhoto().id()));
        assertEquals(1, photoPosition(fixture.secondPhoto().id()));
        assertEquals(DayType.OPEN_24_HOURS, dayType(fixture.id(), DayOfWeek.MONDAY));
    }

    @Test
    void shouldIncrementRootVersionWhenOnlyNestedCourtChanges() {
        PersistedSportsCenter fixture = persistSportsCenter();
        String updatedCourtName = "Updated Court";
        Court updatedCourt = court(fixture.firstCourtId(), updatedCourtName, (short) 1,
                originalFirstPhotos(fixture));
        SportsCenter plan = plan(fixture, "Center",
                List.of(updatedCourt, originalSecondCourt(fixture)), false);

        assertDoesNotThrow(() -> sportsCenterApplier.apply(fixture.id(), plan, userId));

        assertEquals(updatedCourtName, courtName(fixture.firstCourtId()));
        assertTrue(currentVersion(fixture.id()) > fixture.version());
    }

    @Test
    void shouldRejectStaleVersionWithoutChangingDatabase() {
        PersistedSportsCenter fixture = persistSportsCenter();
        SportsCenterState expectedState = state(fixture);
        long staleVersion = fixture.version() - 1;
        SportsCenter stalePlan = plan(fixture, "Stale update",
                List.of(originalFirstCourt(fixture), originalSecondCourt(fixture)), false, staleVersion);

        assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterApplier.apply(fixture.id(), stalePlan, userId));

        assertEquals(expectedState, state(fixture));
    }

    @Test
    void shouldRollbackSynchronizedChangesAndDeletionTaskWhenTaskSaveFails() {
        PersistedSportsCenter fixture = persistSportsCenter();
        SportsCenterState expectedState = state(fixture);
        RuntimeException expectedException = new IllegalStateException("Pending deletion task save failed");
        Court updatedCourt = court(fixture.firstCourtId(), "Updated Court", (short) 1,
                List.of(photo(fixture.firstPhoto(), (short) 1), photo(fixture.secondPhoto(), (short) 2)));
        SportsCenter plan = plan(fixture, "Updated Center",
                List.of(updatedCourt, originalSecondCourt(fixture)), false);
        Answer<?> repositoryAnswer = Mockito.mockingDetails(pendingImageDeletionRepository)
                .getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object savedTask = repositoryAnswer.answer(invocation);
            entityManager.flush();
            assertNotNull(savedTask);
            assertEquals("Updated Center", centerName(fixture.id()));
            assertEquals(1, pendingDeletionCount(fixture.removedPhotoFirstCourt().imageKey()));
            throw expectedException;
        }).when(pendingImageDeletionRepository).save(any(PendingImageDeletionEntity.class));

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterApplier.apply(fixture.id(), plan, userId));

        assertSame(expectedException, actualException);
        assertEquals(expectedState, state(fixture));
    }

    @Test
    void shouldRollbackWhenDeferredConstraintFailsAtCommit() {
        PersistedSportsCenter fixture = persistSportsCenter();
        SportsCenterState expectedState = state(fixture);
        SportsCenter plan = plan(fixture, "Updated Center",
                List.of(originalFirstCourt(fixture), originalSecondCourt(fixture)), false);

        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            entityManager.flush();
            int updatedRows = jdbcTemplate.update("UPDATE photos SET position = 1 WHERE id = ?",
                    fixture.secondPhoto().id());
            assertEquals(1, updatedRows);
            assertEquals(2, photoCountAtPosition(fixture.firstCourtId(), 1));
            return result;
        }).when(sportsCenterEntitySynchronizer)
                .synchronize(any(SportsCenterEntity.class), any(SportsCenter.class));

        assertThrows(RuntimeException.class, () -> sportsCenterApplier.apply(fixture.id(), plan, userId));

        assertEquals(expectedState, state(fixture));
    }

    @Nested
    class ConcurrentPatches {

        @Test
        void shouldBlockSecondPatchAndRejectItsStalePlan() throws Exception {
            PersistedSportsCenter fixture = persistSportsCenter();
            SportsCenter firstPlan = plan(fixture, "First update",
                    List.of(originalFirstCourt(fixture), originalSecondCourt(fixture)), false);
            SportsCenter secondPlan = plan(fixture, "Second update",
                    List.of(originalFirstCourt(fixture), originalSecondCourt(fixture)), false);
            CountDownLatch firstReachedSynchronizer = new CountDownLatch(1);
            CountDownLatch releaseFirstPatch = new CountDownLatch(1);
            AtomicInteger firstTransactionPid = new AtomicInteger();

            doAnswer(invocation -> {
                Object result = invocation.callRealMethod();
                entityManager.flush();
                firstTransactionPid.set(backendPid());
                firstReachedSynchronizer.countDown();
                if (!releaseFirstPatch.await(15, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("First patch transaction was not released");
                }
                return result;
            }).when(sportsCenterEntitySynchronizer).synchronize(any(SportsCenterEntity.class), any(SportsCenter.class));

            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<SportsCenterApplyResult> firstPatch = executor.submit(
                        () -> sportsCenterApplier.apply(fixture.id(), firstPlan, userId));
                assertTrue(firstReachedSynchronizer.await(10, TimeUnit.SECONDS));

                Future<SportsCenterApplyResult> secondPatch = executor.submit(
                        () -> sportsCenterApplier.apply(fixture.id(), secondPlan, userId));
                await().atMost(Duration.ofSeconds(10)).until(() -> isBlockedBy(firstTransactionPid.get()));
                assertFalse(firstPatch.isDone());
                assertFalse(secondPatch.isDone());

                releaseFirstPatch.countDown();
                SportsCenterApplyResult firstResult = assertDoesNotThrow(() -> firstPatch.get(10, TimeUnit.SECONDS));
                assertEquals(List.of(), firstResult.deletedImageKeys());
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> secondPatch.get(10, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
                assertEquals("First update", centerName(fixture.id()));
                assertTrue(currentVersion(fixture.id()) > fixture.version());
            } finally {
                releaseFirstPatch.countDown();
                executor.shutdownNow();
                assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            }
        }
    }

    @Test
    void shouldCompleteCreatorPatchBeforeRevocationWhenPatchLocksUserFirst() throws Exception {
        Long creatorId = user("creator", UserRole.CENTER_CREATOR);
        SportsCenter center = sportsCenter(creatorId, Set.of());
        String expectedName = "Updated Center";
        Set<String> expectedRoles = Set.of("USER");
        SportsCenter plan = patchPlan(center, expectedName);
        CountDownLatch patchLocked = new CountDownLatch(1), finishPatch = new CountDownLatch(1);
        AtomicInteger patchPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            patchPid.set(backendPid());
            patchLocked.countDown();
            assertTrue(finishPatch.await(10, TimeUnit.SECONDS), "Patch was not released");
            return result;
        }).when(appUserRepository).findByIdForShare(creatorId);
        doAnswer(invocation -> {
            revocationPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(creatorId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, creatorId));
            try {
                assertTrue(patchLocked.await(5, TimeUnit.SECONDS), "Patch did not acquire the lock");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(revocationPid.get(), patchPid.get()));
                assertFalse(patch.isDone());
                assertFalse(revocation.isDone());
                finishPatch.countDown();

                assertDoesNotThrow(() -> patch.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishPatch.countDown();
            }
        }

        assertEquals(expectedName, centerName(center.id()));
        assertEquals(expectedRoles, roles(creatorId));
        assertNull(ownerId(center.id()));
    }

    @Test
    void shouldRejectCreatorPatchWhenRevocationCommitsBeforeAccessCheck() throws Exception {
        Long creatorId = user("creator", UserRole.CENTER_CREATOR);
        SportsCenter center = sportsCenter(creatorId, Set.of());
        String expectedName = "Center";
        Set<String> expectedRoles = Set.of("USER");
        SportsCenter plan = patchPlan(center, "Updated Center");
        CountDownLatch revocationLocked = new CountDownLatch(1), finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger(), patchPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            revocationPid.set(backendPid());
            revocationLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Revocation was not released");
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(creatorId);
        doAnswer(invocation -> {
            patchPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(creatorId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(
                    () -> userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR));
            try {
                assertTrue(revocationLocked.await(5, TimeUnit.SECONDS), "Revocation did not acquire the lock");
                Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, creatorId));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(patchPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(patch.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> patch.get(5, TimeUnit.SECONDS));
                assertInstanceOf(AccessDeniedException.class, failure.getCause());
            } finally {
                finishRevocation.countDown();
            }
        }

        assertEquals(expectedName, centerName(center.id()));
        assertEquals(expectedRoles, roles(creatorId));
        assertNull(ownerId(center.id()));
    }

    @Test
    void shouldCompleteAdminPatchBeforeRevocationWhenPatchLocksUserFirst() throws Exception {
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        SportsCenter center = sportsCenter(null, Set.of(adminId));
        String expectedName = "Updated Center";
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();
        SportsCenter plan = patchPlan(center, expectedName);
        CountDownLatch patchLocked = new CountDownLatch(1), finishPatch = new CountDownLatch(1);
        AtomicInteger patchPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            patchPid.set(backendPid());
            patchLocked.countDown();
            assertTrue(finishPatch.await(10, TimeUnit.SECONDS), "Patch was not released");
            return result;
        }).when(appUserRepository).findByIdForShare(adminId);
        doAnswer(invocation -> {
            revocationPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(adminId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, adminId));
            try {
                assertTrue(patchLocked.await(5, TimeUnit.SECONDS), "Patch did not acquire the lock");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(adminId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(revocationPid.get(), patchPid.get()));
                assertFalse(patch.isDone());
                assertFalse(revocation.isDone());
                finishPatch.countDown();

                assertDoesNotThrow(() -> patch.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishPatch.countDown();
            }
        }

        assertEquals(expectedName, centerName(center.id()));
        assertEquals(expectedRoles, roles(adminId));
        assertEquals(expectedAdmins, adminIds(center.id()));
    }

    @Test
    void shouldRejectAdminPatchWhenRevocationCommitsBeforeAccessCheck() throws Exception {
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        SportsCenter center = sportsCenter(null, Set.of(adminId));
        String expectedName = "Center";
        Set<String> expectedRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();
        SportsCenter plan = patchPlan(center, "Updated Center");
        CountDownLatch revocationLocked = new CountDownLatch(1), finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger(), patchPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            revocationPid.set(backendPid());
            revocationLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Revocation was not released");
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(adminId);
        doAnswer(invocation -> {
            patchPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(adminId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(() -> userRoleService.removeRole(adminId, UserRole.CENTER_ADMIN));
            try {
                assertTrue(revocationLocked.await(5, TimeUnit.SECONDS), "Revocation did not acquire the lock");
                Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, adminId));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(patchPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(patch.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> patch.get(5, TimeUnit.SECONDS));
                assertInstanceOf(AccessDeniedException.class, failure.getCause());
            } finally {
                finishRevocation.countDown();
            }
        }

        assertEquals(expectedName, centerName(center.id()));
        assertEquals(expectedRoles, roles(adminId));
        assertEquals(expectedAdmins, adminIds(center.id()));
    }

    @Test
    void shouldRejectStaleOwnerPatchWhenAnotherAdminIsRevokedBeforeApply() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        SportsCenter center = sportsCenter(ownerId, Set.of(adminId));
        String expectedName = "Center";
        Set<String> expectedAdminRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();
        SportsCenter plan = patchPlan(center, "Updated Center");
        CountDownLatch revocationLocked = new CountDownLatch(1), finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger(), patchPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            revocationPid.set(backendPid());
            revocationLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Revocation was not released");
            return result;
        }).when(sportsCenterRepository).findAllByAdminIdForUpdate(adminId);
        doAnswer(invocation -> {
            patchPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForUpdate(center.id());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(() -> userRoleService.removeRole(adminId, UserRole.CENTER_ADMIN));
            try {
                assertTrue(revocationLocked.await(5, TimeUnit.SECONDS), "Revocation did not acquire the lock");
                Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, ownerId));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(patchPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(patch.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> patch.get(5, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
            } finally {
                finishRevocation.countDown();
            }
        }

        assertEquals(expectedName, centerName(center.id()));
        assertEquals(ownerId, ownerId(center.id()));
        assertEquals(expectedAdminRoles, roles(adminId));
        assertEquals(expectedAdmins, adminIds(center.id()));
    }

    @Test
    void shouldPreserveOwnerPatchWhenItLocksCenterBeforeAnotherAdminRevocation() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long adminId = user("admin", UserRole.CENTER_ADMIN);
        SportsCenter center = sportsCenter(ownerId, Set.of(adminId));
        String expectedName = "Updated Center";
        Set<String> expectedAdminRoles = Set.of("USER");
        Set<Long> expectedAdmins = Set.of();
        SportsCenter plan = patchPlan(center, expectedName);
        CountDownLatch patchLocked = new CountDownLatch(1), finishPatch = new CountDownLatch(1);
        AtomicInteger patchPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            patchPid.set(backendPid());
            patchLocked.countDown();
            assertTrue(finishPatch.await(10, TimeUnit.SECONDS), "Patch was not released");
            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(center.id());
        doAnswer(invocation -> {
            revocationPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findAllByAdminIdForUpdate(adminId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, ownerId));
            try {
                assertTrue(patchLocked.await(5, TimeUnit.SECONDS), "Patch did not acquire the lock");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(adminId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(revocationPid.get(), patchPid.get()));
                assertFalse(patch.isDone());
                assertFalse(revocation.isDone());
                finishPatch.countDown();

                assertDoesNotThrow(() -> patch.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishPatch.countDown();
            }
        }

        assertEquals(expectedName, centerName(center.id()));
        assertEquals(ownerId, ownerId(center.id()));
        assertEquals(expectedAdminRoles, roles(adminId));
        assertEquals(expectedAdmins, adminIds(center.id()));
    }

    @Test
    void shouldRejectPatchWhenDeletionCommitsFirst() throws Exception {
        Long creatorId = user("creator", UserRole.CENTER_CREATOR);
        SportsCenter center = sportsCenter(creatorId, Set.of());
        SportsCenter plan = patchPlan(center, "Updated Center");
        CountDownLatch deletionLocked = new CountDownLatch(1), finishDeletion = new CountDownLatch(1);
        AtomicInteger deletionPid = new AtomicInteger(), patchPid = new AtomicInteger();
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
                deletionPid.set(backendPid());
                deletionLocked.countDown();
                assertTrue(finishDeletion.await(10, TimeUnit.SECONDS), "Deletion was not released");
            }
            return result;
        }).when(sportsCenterRepository).findByIdForUpdate(center.id());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> deletion = executor.submit(
                    () -> sportsCenterDeletionTransaction.delete(center.id(), center.version(), creatorId));
            try {
                assertTrue(deletionLocked.await(5, TimeUnit.SECONDS), "Deletion did not acquire the lock");
                Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, creatorId));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(patchPid.get(), deletionPid.get()));
                assertFalse(deletion.isDone());
                assertFalse(patch.isDone());
                finishDeletion.countDown();

                assertDoesNotThrow(() -> deletion.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> patch.get(5, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
            } finally {
                finishDeletion.countDown();
            }
        }

        assertFalse(sportsCenterRepository.existsById(center.id()));
    }

    @Test
    void shouldRejectStaleDeletionWhenPatchCommitsFirst() throws Exception {
        Long creatorId = user("creator", UserRole.CENTER_CREATOR);
        SportsCenter center = sportsCenter(creatorId, Set.of());
        String expectedName = "Updated Center";
        SportsCenter plan = patchPlan(center, expectedName);
        CountDownLatch patchLocked = new CountDownLatch(1), finishPatch = new CountDownLatch(1);
        AtomicInteger patchPid = new AtomicInteger(), deletionPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        doAnswer(invocation -> {
            boolean first = firstLock.compareAndSet(true, false);
            if (!first) {
                deletionPid.set(backendPid());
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
            Future<?> patch = executor.submit(() -> sportsCenterApplier.apply(center.id(), plan, creatorId));
            try {
                assertTrue(patchLocked.await(5, TimeUnit.SECONDS), "Patch did not acquire the lock");
                Future<?> deletion = executor.submit(
                        () -> sportsCenterDeletionTransaction.delete(center.id(), center.version(), creatorId));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isBlockedBy(deletionPid.get(), patchPid.get()));
                assertFalse(patch.isDone());
                assertFalse(deletion.isDone());
                finishPatch.countDown();

                assertDoesNotThrow(() -> patch.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> deletion.get(5, TimeUnit.SECONDS));
                assertInstanceOf(SportsCenterVersionConflictException.class, failure.getCause());
            } finally {
                finishPatch.countDown();
            }
        }

        assertTrue(sportsCenterRepository.existsById(center.id()));
        assertEquals(expectedName, centerName(center.id()));
    }

    private Long user(String username, UserRole role) {
        AppUserEntity user = new AppUserEntity(username + "-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        user.addRole(role);
        return appUserRepository.save(user).getId();
    }

    private SportsCenter sportsCenter(Long ownerId, Set<Long> adminIds) {
        SportsCenterEntity center = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        center.setOwnerId(ownerId);
        for (DayOfWeek day : DayOfWeek.values()) {
            center.addDaySchedule(new DayScheduleEntity(center, day, DayType.DAY_OFF));
        }
        sportsCenterRepository.save(center);
        for (Long adminId : adminIds) {
            jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                    center.getId(), adminId);
        }
        Map<DayOfWeek, DaySchedule> schedule = new EnumMap<>(DayOfWeek.class);
        for (DayScheduleEntity day : center.getWeekSchedule()) {
            schedule.put(day.getDayOfWeek(), new DayScheduleDayOff(day.getId()));
        }
        return new SportsCenter(center.getId(), center.getVersion(), false, ownerId, "Center", "Moscow", "Lenina 1",
                new WeekSchedule(schedule), "+79001234567", List.of());
    }

    private SportsCenter patchPlan(SportsCenter center, String name) {
        return new SportsCenter(center.id(), center.version(), center.approved(), center.ownerId(), name, center.city(),
                center.address(), center.weekSchedule(), center.phone(), center.courts());
    }

    private Long ownerId(UUID centerId) {
        return jdbcTemplate.queryForObject("SELECT owner_id FROM sports_center WHERE id = ?", Long.class, centerId);
    }

    private Set<Long> adminIds(UUID centerId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, centerId));
    }

    private Set<String> roles(Long userId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
    }

    private PersistedSportsCenter persistSportsCenter() {
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        for (DayOfWeek day : DayOfWeek.values()) {
            DayScheduleEntity schedule = new DayScheduleEntity(sportsCenter, day, DayType.DAY_OFF);
            sportsCenter.addDaySchedule(schedule);
        }

        CourtEntity firstCourt = courtEntity(sportsCenter, "Court 1", (short) 1, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, CourtMarking.BASKETBALL_ONLY);
        PhotoEntity firstPhoto = addPhoto(firstCourt, (short) 1);
        PhotoEntity secondPhoto = addPhoto(firstCourt, (short) 2);
        PhotoEntity removedPhotoFirstCourt = addPhoto(firstCourt, (short) 3);
        sportsCenter.addCourt(firstCourt);

        CourtEntity secondCourt = courtEntity(sportsCenter, "Court 2", (short) 2, CourtType.OUTDOOR,
                CourtConfiguration.ONE_HOOP, CourtMaterial.ASPHALT, false, CourtMarking.PARTIAL);
        PhotoEntity removedPhotoSecondCourt = addPhoto(secondCourt, (short) 1);
        sportsCenter.addCourt(secondCourt);

        sportsCenterRepository.save(sportsCenter);
        Map<DayOfWeek, UUID> scheduleIds = new EnumMap<>(DayOfWeek.class);
        sportsCenter.getWeekSchedule().forEach(schedule -> scheduleIds.put(schedule.getDayOfWeek(), schedule.getId()));
        return new PersistedSportsCenter(sportsCenter.getId(), currentVersion(sportsCenter.getId()),
                Map.copyOf(scheduleIds), firstCourt.getId(), secondCourt.getId(), testPhoto(firstPhoto),
                testPhoto(secondPhoto), testPhoto(removedPhotoFirstCourt), testPhoto(removedPhotoSecondCourt));
    }

    private SportsCenterState state(PersistedSportsCenter fixture) {
        return new SportsCenterState(centerName(fixture.id()), currentVersion(fixture.id()),
                courtName(fixture.firstCourtId()), courtPosition(fixture.firstCourtId()),
                courtPosition(fixture.secondCourtId()), photoPosition(fixture.firstPhoto().id()),
                photoPosition(fixture.secondPhoto().id()), courtCount(fixture.id()), photoCount(fixture.id()),
                dayType(fixture.id(), DayOfWeek.MONDAY), pendingDeletionCount(fixture));
    }

    private SportsCenter plan(PersistedSportsCenter fixture, String name, List<Court> courts,
                              boolean replaceMonday) {
        return plan(fixture, name, courts, replaceMonday, fixture.version());
    }

    private SportsCenter plan(PersistedSportsCenter fixture, String name, List<Court> courts,
                              boolean replaceMonday, long version) {
        return new SportsCenter(fixture.id(), version, false, null, name, "Moscow", "Lenina 1",
                weekSchedule(fixture, replaceMonday), "+79001234567", courts);
    }

    private WeekSchedule weekSchedule(PersistedSportsCenter fixture, boolean replaceMonday) {
        Map<DayOfWeek, DaySchedule> schedule = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            DaySchedule daySchedule = replaceMonday && day == DayOfWeek.MONDAY
                    ? new DayScheduleOpen24Hours(null)
                    : new DayScheduleDayOff(fixture.scheduleIds().get(day));
            schedule.put(day, daySchedule);
        }
        return new WeekSchedule(schedule);
    }

    private Court originalFirstCourt(PersistedSportsCenter fixture) {
        return court(fixture.firstCourtId(), "Court 1", (short) 1, originalFirstPhotos(fixture));
    }

    private List<Photo> originalFirstPhotos(PersistedSportsCenter fixture) {
        return List.of(photo(fixture.firstPhoto(), (short) 1), photo(fixture.secondPhoto(), (short) 2),
                photo(fixture.removedPhotoFirstCourt(), (short) 3));
    }

    private Court originalSecondCourt(PersistedSportsCenter fixture) {
        return secondCourt(fixture, (short) 2);
    }

    private Court secondCourt(PersistedSportsCenter fixture, short position) {
        return new Court(fixture.secondCourtId(), "Court 2", position, CourtType.OUTDOOR,
                CourtConfiguration.ONE_HOOP, CourtMaterial.ASPHALT, false, (short) 300,
                CourtMarking.PARTIAL, List.of(photo(fixture.removedPhotoSecondCourt(), (short) 1)));
    }

    private Court court(UUID id, String name, short position, List<Photo> photos) {
        return new Court(id, name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos);
    }

    private CourtEntity courtEntity(SportsCenterEntity sportsCenter, String name, short position, CourtType type,
                                    CourtConfiguration configuration, CourtMaterial material, boolean lighting,
                                    CourtMarking marking) {
        return new CourtEntity(sportsCenter, name, position, type, configuration, material, lighting, (short) 305,
                marking);
    }

    private PhotoEntity addPhoto(CourtEntity court, short position) {
        PhotoEntity photo = new PhotoEntity(court, imageKey(), "image/jpeg", 100L, position);
        court.addPhoto(photo);
        return photo;
    }

    private TestPhoto testPhoto(PhotoEntity photo) {
        return new TestPhoto(photo.getId(), photo.getName());
    }

    private Photo photo(TestPhoto photo, short position) {
        return new Photo(photo.id(), photo.imageKey(), "image/jpeg", 100L, position);
    }

    private String centerName(UUID sportsCenterId) {
        return jdbcTemplate.queryForObject("SELECT name FROM sports_center WHERE id = ?", String.class,
                sportsCenterId);
    }

    private long currentVersion(UUID sportsCenterId) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT version FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
    }

    private String courtName(UUID courtId) {
        return jdbcTemplate.queryForObject("SELECT name FROM courts WHERE id = ?", String.class, courtId);
    }

    private int courtPosition(UUID courtId) {
        return intValue("SELECT position FROM courts WHERE id = ?", courtId);
    }

    private int photoPosition(UUID photoId) {
        return intValue("SELECT position FROM photos WHERE id = ?", photoId);
    }

    private boolean photoExists(UUID photoId) {
        return intValue("SELECT COUNT(*) FROM photos WHERE id = ?", photoId) > 0;
    }

    private int courtCount(UUID sportsCenterId) {
        return intValue("SELECT COUNT(*) FROM courts WHERE sports_center_id = ?", sportsCenterId);
    }

    private int photoCount(UUID sportsCenterId) {
        return intValue("""
                SELECT COUNT(*) FROM photos p
                JOIN courts c ON c.id = p.court_id
                WHERE c.sports_center_id = ?
                """, sportsCenterId);
    }

    private int photoCountAtPosition(UUID courtId, int position) {
        return intValue("SELECT COUNT(*) FROM photos WHERE court_id = ? AND position = ?", courtId, position);
    }

    private DayType dayType(UUID sportsCenterId, DayOfWeek day) {
        String value = jdbcTemplate.queryForObject("""
                SELECT day_type FROM day_schedule
                WHERE sports_center_id = ? AND day_of_week = ?
                """, String.class, sportsCenterId, day.name());
        return DayType.valueOf(value);
    }

    private int pendingDeletionCount(String imageKey) {
        return intValue("SELECT COUNT(*) FROM pending_image_deletion WHERE image_key = ?", imageKey);
    }

    private int pendingDeletionCount(PersistedSportsCenter fixture) {
        return intValue("""
                SELECT COUNT(*) FROM pending_image_deletion
                WHERE image_key IN (?, ?, ?, ?)
                """, fixture.firstPhoto().imageKey(), fixture.secondPhoto().imageKey(),
                fixture.removedPhotoFirstCourt().imageKey(), fixture.removedPhotoSecondCourt().imageKey());
    }

    private int backendPid() {
        return ((Number) entityManager.createNativeQuery("SELECT pg_backend_pid()").getSingleResult()).intValue();
    }

    private boolean isBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, blockingPid, waitingPid));
    }

    private boolean isBlockedBy(int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_stat_activity activity
                    WHERE activity.pid <> ? AND ? = ANY(pg_blocking_pids(activity.pid))
                )
                """, Boolean.class, blockingPid, blockingPid));
    }

    private int intValue(String sql, Object... args) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Integer.class, args));
    }

    private String imageKey() {
        return UUID.randomUUID() + ".jpg";
    }

    private record TestPhoto(UUID id, String imageKey) {
    }

    private record PersistedSportsCenter(
            UUID id,
            long version,
            Map<DayOfWeek, UUID> scheduleIds,
            UUID firstCourtId,
            UUID secondCourtId,
            TestPhoto firstPhoto,
            TestPhoto secondPhoto,
            TestPhoto removedPhotoFirstCourt,
            TestPhoto removedPhotoSecondCourt
    ) {
    }

    private record SportsCenterState(
            String name,
            long version,
            String firstCourtName,
            int firstCourtPosition,
            int secondCourtPosition,
            int firstPhotoPosition,
            int secondPhotoPosition,
            int courtCount,
            int photoCount,
            DayType mondayType,
            int pendingDeletionCount
    ) {
    }
}
