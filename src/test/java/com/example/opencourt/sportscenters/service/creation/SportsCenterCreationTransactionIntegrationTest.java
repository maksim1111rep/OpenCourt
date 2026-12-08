package com.example.opencourt.sportscenters.service.creation;

import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterCreationTransactionIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @Autowired
    private SportsCenterCreationTransaction sportsCenterCreationTransaction;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    private Long creatorId;

    @BeforeEach
    void setUpUser() {
        AppUserEntity creator = new AppUserEntity("user15", "encoded-password");
        creator.addRole(UserRole.CENTER_CREATOR);
        creatorId = appUserRepository.save(creator).getId();
    }

    @AfterEach
    void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE app_users CASCADE");
    }

    @Test
    public void shouldPersistSportsCenterWhenCreatorHasAccess() {
        SportsCenter sportsCenter = sportsCenter("Center");
        Map<String, Object> expectedData = Map.of("owner_id", creatorId, "name", "Center", "city", "Moscow",
                "address", "Lenina 1", "phone", "+79001234567", "approved", false);

        SportsCenter savedSportsCenter = assertDoesNotThrow(() -> sportsCenterCreationTransaction.create(sportsCenter));

        assertNotNull(savedSportsCenter.id());
        assertNotNull(savedSportsCenter.version());
        Map<String, Object> returnedData = Map.of("owner_id", savedSportsCenter.ownerId(),
                "name", savedSportsCenter.name(), "city", savedSportsCenter.city(),
                "address", savedSportsCenter.address(), "phone", savedSportsCenter.phone(),
                "approved", savedSportsCenter.approved());
        Map<String, Object> persistedData = jdbcTemplate.queryForMap("""
                SELECT owner_id, name, city, address, phone, approved
                FROM sports_center WHERE id = ?
                """, savedSportsCenter.id());
        assertEquals(expectedData, returnedData);
        assertEquals(expectedData, persistedData);
        assertEquals(savedSportsCenter.version(), jdbcTemplate.queryForObject(
                "SELECT version FROM sports_center WHERE id = ?", Long.class, savedSportsCenter.id()));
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

    private boolean isBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_stat_activity
                    WHERE pid = ? AND ? = ANY(pg_blocking_pids(pid))
                )
                """, Boolean.class, waitingPid, blockingPid));
    }
}
