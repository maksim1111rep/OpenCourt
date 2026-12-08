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
import org.junit.jupiter.api.AfterEach;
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

    @Autowired
    private SportsCenterService sportsCenterService;

    @Autowired
    private AppUserRepository appUserRepository;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private SportsCenterApplier sportsCenterApplier;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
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

    private Long user(String username, UserRole... roles) {
        AppUserEntity user = new AppUserEntity(username, "encoded-password");
        for (UserRole role : roles) {
            user.addRole(role);
        }
        return appUserRepository.save(user).getId();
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
