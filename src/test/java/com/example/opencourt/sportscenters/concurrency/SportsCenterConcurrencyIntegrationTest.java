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
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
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
}
