package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AdminSportsCenterServiceIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AdminSportsCenterService adminSportsCenterService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SportsCenterApplier sportsCenterApplier;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    public void shouldExcludeApprovedCentersWhenGettingPendingCenters() {
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID();
        String name1 = "Center B", city1 = "Moscow", address1 = "Lenina 1", phone1 = "+79001234567";
        String name2 = "Center A", city2 = "Saint Petersburg", address2 = "Nevsky 1", phone2 = "+79001234568";
        Long ownerId = jdbcTemplate.queryForObject("""
                INSERT INTO app_users (username, password_hash) VALUES ('owner1', 'encoded-password') RETURNING id
                """, Long.class);
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city, address, phone, approved, owner_id)
                VALUES (?, ?, ?, ?, ?, false, ?),
                       (?, ?, ?, ?, ?, true, NULL)
                """, id1, name1, city1, address1, phone1, ownerId, id2, name2, city2, address2, phone2);
        List<PendingSportsCenterResponse> expectedContent = List.of(
                new PendingSportsCenterResponse(id1, name1, city1, address1, phone1, ownerId));
        long expectedTotalElements = 1;

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, 10));

        assertEquals(expectedContent, result.getContent());
        assertEquals(expectedTotalElements, result.getTotalElements());
    }

    @Test
    public void shouldSortByIdWhenPendingCentersHaveSameName() {
        List<UUID> ids = new ArrayList<>(List.of(UUID.randomUUID(), UUID.randomUUID()));
        ids.sort(Comparator.comparing(UUID::toString));
        UUID id1 = ids.getFirst(), id2 = ids.getLast();
        String name = "Center";
        String city1 = "Moscow", address1 = "Lenina 1", phone1 = "+79001234567";
        String city2 = "Saint Petersburg", address2 = "Nevsky 1", phone2 = "+79001234568";
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city, address, phone, approved)
                VALUES (?, ?, ?, ?, ?, false),
                       (?, ?, ?, ?, ?, false)
                """, id2, name, city2, address2, phone2, id1, name, city1, address1, phone1);
        List<PendingSportsCenterResponse> expectedContent = List.of(
                new PendingSportsCenterResponse(id1, name, city1, address1, phone1, null),
                new PendingSportsCenterResponse(id2, name, city2, address2, phone2, null));

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, 10));

        assertEquals(expectedContent, result.getContent());
    }

    @Test
    public void shouldReturnRequestedPagesWhenPendingCentersExceedPageSize() {
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID(), id3 = UUID.randomUUID();
        String name1 = "Center C", city1 = "Moscow", address1 = "Lenina 3", phone1 = "+79001234567";
        String name2 = "Center A", city2 = "Saint Petersburg", address2 = "Nevsky 1", phone2 = "+79001234568";
        String name3 = "Center B", city3 = "Moscow", address3 = "Lenina 2", phone3 = "+79001234569";
        int pageSize = 2, expectedTotalPages = 2;
        long expectedTotalElements = 3;
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city, address, phone, approved)
                VALUES (?, ?, ?, ?, ?, false),
                       (?, ?, ?, ?, ?, false),
                       (?, ?, ?, ?, ?, false)
                """, id1, name1, city1, address1, phone1, id2, name2, city2, address2, phone2,
                id3, name3, city3, address3, phone3);
        List<PendingSportsCenterResponse> expectedFirstContent = List.of(
                new PendingSportsCenterResponse(id2, name2, city2, address2, phone2, null),
                new PendingSportsCenterResponse(id3, name3, city3, address3, phone3, null));
        List<PendingSportsCenterResponse> expectedSecondContent = List.of(
                new PendingSportsCenterResponse(id1, name1, city1, address1, phone1, null));
        List<PendingSportsCenterResponse> expectedThirdContent = List.of();

        Page<PendingSportsCenterResponse> firstPage = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, pageSize));
        Page<PendingSportsCenterResponse> secondPage = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(1, pageSize));
        Page<PendingSportsCenterResponse> thirdPage = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(2, pageSize));

        assertEquals(expectedFirstContent, firstPage.getContent());
        assertEquals(expectedSecondContent, secondPage.getContent());
        assertEquals(expectedThirdContent, thirdPage.getContent());
        List<Page<PendingSportsCenterResponse>> pages = List.of(firstPage, secondPage, thirdPage);
        for (int pageNumber = 0; pageNumber < pages.size(); pageNumber++) {
            Page<PendingSportsCenterResponse> page = pages.get(pageNumber);
            assertEquals(pageNumber, page.getNumber());
            assertEquals(pageSize, page.getSize());
            assertEquals(expectedTotalElements, page.getTotalElements());
            assertEquals(expectedTotalPages, page.getTotalPages());
        }
    }

    @Test
    public void shouldReturnEmptyPageWhenNoPendingCentersExist() {
        UUID id = UUID.randomUUID();
        String name = "Center", city = "Moscow", address = "Lenina 1", phone = "+79001234567";
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city, address, phone, approved)
                VALUES (?, ?, ?, ?, ?, true)
                """, id, name, city, address, phone);
        List<PendingSportsCenterResponse> expectedContent = List.of();
        long expectedTotalElements = 0;
        int expectedTotalPages = 0;

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, 10));

        assertEquals(expectedContent, result.getContent());
        assertEquals(expectedTotalElements, result.getTotalElements());
        assertEquals(expectedTotalPages, result.getTotalPages());
    }

    @Test
    public void shouldPersistApprovalAndIncrementVersion() {
        Long userId = headAdmin();
        SportsCenter center = sportsCenter(userId, false);
        CenterState expectedState = new CenterState(center.version() + 1, true, userId,
                "Center", "Moscow", "Lenina 1", "+79001234567");

        assertDoesNotThrow(() -> adminSportsCenterService.approve(center.id(), center.version(), userId));

        assertEquals(expectedState, centerState(center.id()));
    }

    @Test
    public void shouldPreserveVersionWhenApprovingAlreadyApprovedCenter() {
        Long userId = headAdmin();
        SportsCenter center = sportsCenter(userId, true);
        CenterState expectedState = new CenterState(center.version(), true, userId,
                "Center", "Moscow", "Lenina 1", "+79001234567");

        assertDoesNotThrow(() -> adminSportsCenterService.approve(center.id(), center.version(), userId));

        assertEquals(expectedState, centerState(center.id()));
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

    private int backendPid() {
        return ((Number) entityManager.createNativeQuery("SELECT pg_backend_pid()").getSingleResult()).intValue();
    }

    private boolean isBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, blockingPid, waitingPid));
    }

    private record CenterState(long version, boolean approved, Long ownerId, String name,
                               String city, String address, String phone) {}
}
