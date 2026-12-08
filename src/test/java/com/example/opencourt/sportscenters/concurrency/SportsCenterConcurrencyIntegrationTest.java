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
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

    @Autowired
    private AppUserRepository appUserRepository;

    private Long userId;

    @Autowired
    private SportsCenterService sportsCenterService;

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

    @MockitoBean
    private StorageService storageService;

    @BeforeEach
    void setUpUser() {
        AppUserEntity user = new AppUserEntity("admin-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        userId = appUserRepository.save(user).getId();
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
