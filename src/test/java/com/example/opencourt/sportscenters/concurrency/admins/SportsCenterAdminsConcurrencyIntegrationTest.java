package com.example.opencourt.sportscenters.concurrency.admins;

import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.service.admins.query.SportsCenterAdminsReader;
import com.example.opencourt.sportscenters.service.admins.query.access.CenterCreatorAdminsReadAccessRule;
import com.example.opencourt.sportscenters.service.admins.query.access.HeadAdminAdminsReadAccessRule;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.persistence.AppUsersRoleEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.repository.AppUsersRoleRepository;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.util.List;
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

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterAdminsConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @MockitoSpyBean
    private SportsCenterAdminsReader sportsCenterAdminsReader;

    @Autowired
    private SportsCenterService sportsCenterService;

    @MockitoSpyBean
    private HeadAdminAdminsReadAccessRule headAdminReadAccessRule;

    @MockitoSpyBean
    private CenterCreatorAdminsReadAccessRule creatorReadAccessRule;

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @MockitoSpyBean
    private AppUsersRoleRepository appUsersRoleRepository;

    @MockitoSpyBean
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
    public void shouldPreserveAdminsSnapshotWhenRolesChangeDuringReading() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN);
        Long borisId = user("Boris", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(anyaId, borisId));
        Set<UserRole> originalRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<UserRole> updatedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(anyaId, "Anya1", originalRoles),
                new AppUserResponse(borisId, "Boris", originalRoles));
        Page<AppUserResponse> expectedPage = new PageImpl<>(expectedAdmins, PageRequest.of(0, 2), 2);
        List<AppUserResponse> expectedUpdatedAdmins = List.of(
                new AppUserResponse(anyaId, "Anya1", originalRoles),
                new AppUserResponse(borisId, "Boris", updatedRoles));
        Page<AppUserResponse> expectedUpdatedPage = new PageImpl<>(expectedUpdatedAdmins, PageRequest.of(0, 2), 2);
        CountDownLatch rolesLookupStarted = new CountDownLatch(1), releaseRolesLookup = new CountDownLatch(1);
        AtomicBoolean pauseRolesLookup = new AtomicBoolean(true);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUsersRoleRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            if (pauseRolesLookup.compareAndSet(true, false)) {
                rolesLookupStarted.countDown();
                awaitRelease(releaseRolesLookup);
            }
            return repositoryAnswer.answer(invocation);
        }).when(appUsersRoleRepository).findAllRolesByUserIds(anyCollection());
        TransactionTemplate outerTransaction = new TransactionTemplate(transactionManager);
        outerTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<Page<AppUserResponse>> reading = executor.submit(() -> outerTransaction.execute(
                    status -> sportsCenterAdminsReader.read(0, 2, centerId)));
            try {
                assertTrue(rolesLookupStarted.await(5, TimeUnit.SECONDS), "Admin roles lookup did not start");
                assertDoesNotThrow(() -> userRoleService.addRole(borisId, UserRole.CENTER_CREATOR));
                Set<UserRole> actualRoles = Set.copyOf(appUsersRoleRepository.findAllRolesByUserIds(List.of(borisId))
                        .stream().map(AppUsersRoleEntity::getRole).toList());
                assertEquals(updatedRoles, actualRoles);
                releaseRolesLookup.countDown();

                Page<AppUserResponse> actualPage = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                assertEquals(expectedPage, actualPage);
            } finally {
                releaseRolesLookup.countDown();
            }
        }

        Page<AppUserResponse> updatedPage = assertDoesNotThrow(() -> sportsCenterAdminsReader.read(0, 2, centerId));
        assertEquals(expectedUpdatedPage, updatedPage);
    }

    @Test
    public void shouldReadCommittedAdminsWhenUserHasNoKeyUpdateLock() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long adminId = user("Boris", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(adminId));
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<UserRole> expectedUpdatedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        List<AppUserResponse> expectedAdmins = List.of(new AppUserResponse(adminId, "Boris", expectedRoles));
        Page<AppUserResponse> expectedPage = new PageImpl<>(expectedAdmins, PageRequest.of(0, 2), 1);
        CountDownLatch userLocked = new CountDownLatch(1), releaseUser = new CountDownLatch(1);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> holder = executor.submit(() -> transaction.executeWithoutResult(status -> {
                userRoleService.addRole(adminId, UserRole.CENTER_CREATOR);
                entityManager.flush();
                userLocked.countDown();
                awaitRelease(releaseUser);
            }));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "User was not locked");
                Future<Page<AppUserResponse>> reading = executor.submit(
                        () -> sportsCenterAdminsReader.read(0, 2, centerId));

                Page<AppUserResponse> actualPage = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                assertFalse(holder.isDone());
                assertEquals(expectedPage, actualPage);
            } finally {
                releaseUser.countDown();
            }
            assertDoesNotThrow(() -> holder.get(5, TimeUnit.SECONDS));
        }

        Set<UserRole> actualRoles = Set.copyOf(appUsersRoleRepository.findAllRolesByUserIds(List.of(adminId))
                .stream().map(AppUsersRoleEntity::getRole).toList());
        assertEquals(expectedUpdatedRoles, actualRoles);
    }

    @Test
    public void shouldBlockAssignmentWhileGetAdminsChecksAccess() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long requestingUserId = user("admin", UserRole.HEAD_ADMIN);
        String assignedUsername = "Boris";
        Long assignedUserId = user(assignedUsername);
        UUID centerId = sportsCenter("Center", ownerId, Set.of());
        Long version = centerVersion(centerId);

        int pageNumber = 0, pageSize = 2, totalElements = 0;
        PageRequest expectedPageRequest = PageRequest.of(pageNumber, pageSize);
        Page<AppUserResponse> expectedAdminsPage =
                new PageImpl<>(List.of(), expectedPageRequest, totalElements);
        SportsCenterAdminsResponse expectedResponse = new SportsCenterAdminsResponse(version, expectedAdminsPage);

        int updatedTotalElements = 1;
        List<AppUserResponse> updatedAppUserResponses = List.of(
                new AppUserResponse(assignedUserId, assignedUsername, Set.of(UserRole.USER, UserRole.CENTER_ADMIN)));
        Page<AppUserResponse> expectedUpdatedAdminsPage =
                new PageImpl<>(updatedAppUserResponses, expectedPageRequest, updatedTotalElements);
        SportsCenterAdminsResponse updatedResponse =
                new SportsCenterAdminsResponse(version + 1, expectedUpdatedAdminsPage);

        CountDownLatch accessChecked = new CountDownLatch(1), releaseReading = new CountDownLatch(1);
        AtomicInteger readingPid = new AtomicInteger(), assignmentPid = new AtomicInteger();
        doAnswer(invocation -> {
            Object allowed = invocation.callRealMethod();
            readingPid.set(backendPid());
            accessChecked.countDown();
            awaitRelease(releaseReading);
            return allowed;
        }).when(headAdminReadAccessRule).allows(any(AppUserEntity.class), any(SportsCenterEntity.class));
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            assignmentPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForUpdate(centerId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> reading = executor.submit(
                    () -> sportsCenterService.getAdmins(centerId, pageNumber, pageSize, requestingUserId));
            try {
                assertTrue(accessChecked.await(5, TimeUnit.SECONDS), "Access check did not start");
                Future<?> assignment = executor.submit(
                        () -> sportsCenterService.assignAdmin(centerId, assignedUserId, version, ownerId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(assignmentPid.get(), readingPid.get()));
                releaseReading.countDown();

                SportsCenterAdminsResponse adminResponse = (SportsCenterAdminsResponse)
                        assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                assertEquals(expectedResponse, adminResponse);
                assertDoesNotThrow(() -> assignment.get(5, TimeUnit.SECONDS));
            } finally {
                releaseReading.countDown();
            }
        }
        SportsCenterAdminsResponse updatedAdminsResponse =
                sportsCenterService.getAdmins(centerId, pageNumber, pageSize, requestingUserId);
        assertEquals(updatedResponse, updatedAdminsResponse);
    }

    @Test
    public void shouldBlockCreatorRevocationWhileGetAdminsChecksAccess() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        UUID centerId = sportsCenter("Center", ownerId, Set.of());
        CountDownLatch accessChecked = new CountDownLatch(1), releaseReading = new CountDownLatch(1);
        AtomicInteger readingPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        doAnswer(invocation -> {
            Object allowed = invocation.callRealMethod();
            readingPid.set(backendPid());
            accessChecked.countDown();
            awaitRelease(releaseReading);
            return allowed;
        }).when(creatorReadAccessRule).allows(any(AppUserEntity.class), any(SportsCenterEntity.class));
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            revocationPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(ownerId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> reading = executor.submit(() -> sportsCenterService.getAdmins(centerId, 0, 2, ownerId));
            try {
                assertTrue(accessChecked.await(5, TimeUnit.SECONDS), "Access check did not start");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(ownerId, UserRole.CENTER_CREATOR));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(revocationPid.get(), readingPid.get()));
                verify(sportsCenterRepository, never()).findAllByOwnerIdForUpdate(ownerId);
                releaseReading.countDown();

                assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                releaseReading.countDown();
            }
        }
    }

    @Test
    public void shouldBlockAssignmentWhileGetAdminsReadsRoles() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long requestingUserId = user("admin", UserRole.HEAD_ADMIN);
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN);
        Long borisId = user("Boris");
        UUID centerId = sportsCenter("Center", ownerId, Set.of(anyaId));
        Long originalVersion = centerVersion(centerId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserResponse expectedAnya = new AppUserResponse(anyaId, "Anya1", expectedRoles);
        AppUserResponse expectedBoris = new AppUserResponse(borisId, "Boris", expectedRoles);
        SportsCenterAdminsResponse expectedResponse = adminsResponse(originalVersion, List.of(expectedAnya));
        CountDownLatch rolesLookupStarted = new CountDownLatch(1), releaseReading = new CountDownLatch(1);
        AtomicInteger readingPid = new AtomicInteger(), assignmentPid = new AtomicInteger();
        Answer<?> centerAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            readingPid.set(backendPid());
            return centerAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForShare(centerId);
        doAnswer(invocation -> {
            assignmentPid.set(backendPid());
            return centerAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForUpdate(centerId);
        Answer<?> rolesAnswer =
                Mockito.mockingDetails(appUsersRoleRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            rolesLookupStarted.countDown();
            awaitRelease(releaseReading);
            return rolesAnswer.answer(invocation);
        }).when(appUsersRoleRepository).findAllRolesByUserIds(anyCollection());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<SportsCenterAdminsResponse> reading = executor.submit(
                    () -> sportsCenterService.getAdmins(centerId, 0, 2, requestingUserId));
            try {
                assertTrue(rolesLookupStarted.await(5, TimeUnit.SECONDS), "Admin roles lookup did not start");
                Future<?> assignment = executor.submit(
                        () -> sportsCenterService.assignAdmin(centerId, borisId, originalVersion, ownerId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(assignmentPid.get(), readingPid.get()));
                releaseReading.countDown();

                SportsCenterAdminsResponse actualResponse = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                assertEquals(expectedResponse, actualResponse);
                assertDoesNotThrow(() -> assignment.get(5, TimeUnit.SECONDS));
            } finally {
                releaseReading.countDown();
            }
        }

        Long updatedVersion = centerVersion(centerId);
        assertTrue(updatedVersion > originalVersion);
        SportsCenterAdminsResponse expectedUpdatedResponse =
                adminsResponse(updatedVersion, List.of(expectedAnya, expectedBoris));
        SportsCenterAdminsResponse updatedResponse = assertDoesNotThrow(
                () -> sportsCenterService.getAdmins(centerId, 0, 2, requestingUserId));
        assertEquals(expectedUpdatedResponse, updatedResponse);
    }

    @Test
    public void shouldBlockCreatorRevocationWhileGetAdminsReadsRoles() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(anyaId));
        Long originalVersion = centerVersion(centerId);
        Set<UserRole> expectedAdminRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<UserRole> expectedOwnerRoles = Set.of(UserRole.USER);
        SportsCenterAdminsResponse expectedResponse = adminsResponse(originalVersion,
                List.of(new AppUserResponse(anyaId, "Anya1", expectedAdminRoles)));
        CountDownLatch rolesLookupStarted = new CountDownLatch(1), releaseReading = new CountDownLatch(1);
        AtomicInteger readingPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        Answer<?> userAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            readingPid.set(backendPid());
            return userAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(ownerId);
        doAnswer(invocation -> {
            revocationPid.set(backendPid());
            return userAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(ownerId);
        Answer<?> rolesAnswer =
                Mockito.mockingDetails(appUsersRoleRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            rolesLookupStarted.countDown();
            awaitRelease(releaseReading);
            return rolesAnswer.answer(invocation);
        }).when(appUsersRoleRepository).findAllRolesByUserIds(anyCollection());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<SportsCenterAdminsResponse> reading = executor.submit(
                    () -> sportsCenterService.getAdmins(centerId, 0, 2, ownerId));
            try {
                assertTrue(rolesLookupStarted.await(5, TimeUnit.SECONDS), "Admin roles lookup did not start");
                Future<?> revocation = executor.submit(
                        () -> userRoleService.removeRole(ownerId, UserRole.CENTER_CREATOR));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(revocationPid.get(), readingPid.get()));
                verify(sportsCenterRepository, never()).findAllByOwnerIdForUpdate(ownerId);
                releaseReading.countDown();

                SportsCenterAdminsResponse actualResponse = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                assertEquals(expectedResponse, actualResponse);
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                releaseReading.countDown();
            }
        }

        Set<UserRole> actualRoles = Set.copyOf(appUsersRoleRepository.findAllRolesByUserIds(List.of(ownerId))
                .stream().map(AppUsersRoleEntity::getRole).toList());
        assertEquals(expectedOwnerRoles, actualRoles);
        assertNull(jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
    }

    @Test
    public void shouldReturnUpdatedAdminsWhenAssignmentCommitsBeforeReading() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long requestingUserId = user("admin", UserRole.HEAD_ADMIN);
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN);
        Long borisId = user("Boris");
        UUID centerId = sportsCenter("Center", ownerId, Set.of(anyaId));
        Long originalVersion = centerVersion(centerId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(anyaId, "Anya1", expectedRoles),
                new AppUserResponse(borisId, "Boris", expectedRoles));
        CountDownLatch assignmentFlushed = new CountDownLatch(1), releaseAssignment = new CountDownLatch(1);
        AtomicInteger assignmentPid = new AtomicInteger(), readingPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            readingPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(sportsCenterRepository).findByIdForShare(centerId);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> assignment = executor.submit(() -> transaction.executeWithoutResult(status -> {
                sportsCenterService.assignAdmin(centerId, borisId, originalVersion, ownerId);
                entityManager.flush();
                assignmentPid.set(backendPid());
                assignmentFlushed.countDown();
                awaitRelease(releaseAssignment);
            }));
            try {
                assertTrue(assignmentFlushed.await(5, TimeUnit.SECONDS), "Assignment was not flushed");
                Future<SportsCenterAdminsResponse> reading = executor.submit(
                        () -> sportsCenterService.getAdmins(centerId, 0, 2, requestingUserId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(readingPid.get(), assignmentPid.get()));
                releaseAssignment.countDown();

                assertDoesNotThrow(() -> assignment.get(5, TimeUnit.SECONDS));
                SportsCenterAdminsResponse actualResponse = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
                Long updatedVersion = centerVersion(centerId);
                assertTrue(updatedVersion > originalVersion);
                SportsCenterAdminsResponse expectedResponse = adminsResponse(updatedVersion, expectedAdmins);
                assertEquals(expectedResponse, actualResponse);
            } finally {
                releaseAssignment.countDown();
            }
        }
    }

    @Test
    public void shouldRejectReadingWhenCreatorRevocationCommitsFirst() throws Exception {
        Long ownerId = user("owner", UserRole.CENTER_CREATOR);
        Long anyaId = user("Anya1", UserRole.CENTER_ADMIN);
        UUID centerId = sportsCenter("Center", ownerId, Set.of(anyaId));
        Long originalVersion = centerVersion(centerId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER);
        CountDownLatch revocationFlushed = new CountDownLatch(1), releaseRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger(), readingPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            readingPid.set(backendPid());
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(ownerId);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(() -> transaction.executeWithoutResult(status -> {
                userRoleService.removeRole(ownerId, UserRole.CENTER_CREATOR);
                entityManager.flush();
                revocationPid.set(backendPid());
                revocationFlushed.countDown();
                awaitRelease(releaseRevocation);
            }));
            try {
                assertTrue(revocationFlushed.await(5, TimeUnit.SECONDS), "Role revocation was not flushed");
                Future<?> reading = executor.submit(() -> sportsCenterService.getAdmins(centerId, 0, 2, ownerId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isBlockedBy(readingPid.get(), revocationPid.get()));
                releaseRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                ExecutionException exception =
                        assertThrows(ExecutionException.class, () -> reading.get(5, TimeUnit.SECONDS));
                assertInstanceOf(AccessDeniedException.class, exception.getCause());
                verifyNoInteractions(sportsCenterAdminsReader);
            } finally {
                releaseRevocation.countDown();
            }
        }

        Set<UserRole> actualRoles = Set.copyOf(appUsersRoleRepository.findAllRolesByUserIds(List.of(ownerId))
                .stream().map(AppUsersRoleEntity::getRole).toList());
        assertEquals(expectedRoles, actualRoles);
        assertNull(jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, centerId));
        assertTrue(centerVersion(centerId) > originalVersion);
    }

    private Long centerVersion(UUID centerId) {
        return jdbcTemplate.queryForObject("SELECT version FROM sports_center WHERE id = ?", Long.class, centerId);
    }

    private SportsCenterAdminsResponse adminsResponse(Long version, List<AppUserResponse> admins) {
        return new SportsCenterAdminsResponse(version, new PageImpl<>(admins, PageRequest.of(0, 2), admins.size()));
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
