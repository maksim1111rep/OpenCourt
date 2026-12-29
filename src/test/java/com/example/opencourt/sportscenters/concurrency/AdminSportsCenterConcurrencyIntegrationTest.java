package com.example.opencourt.sportscenters.concurrency;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AdminSportsCenterConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AdminSportsCenterService adminSportsCenterService;

    @Autowired
    private AppUserRepository appUserRepository;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    public void shouldPreservePendingCentersSnapshotWhenApprovalCommitsDuringReading() throws Exception {
        AppUserEntity admin = new AppUserEntity("admin1", "encoded-password");
        admin.addRole(UserRole.HEAD_ADMIN);
        Long adminId = appUserRepository.save(admin).getId();
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID(), id3 = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city_id, address, phone, approved)
                VALUES (?, 'Center 1', ?, 'Lenina 1', '+79001234567', false),
                       (?, 'Center 2', ?, 'Lenina 2', '+79001234568', false),
                       (?, 'Center 3', ?, 'Lenina 3', '+79001234569', false)
                """, id1, moscowId(), id2, moscowId(), id3, moscowId());
        List<UUID> originalIds = List.of(id1, id2), updatedIds = List.of(id2, id3);
        long originalCount = 3, updatedCount = 2;
        int pageSize = 2, originalPages = 2, updatedPages = 1;
        String countSql = "SELECT COUNT(*) FROM sports_center WHERE approved = false";
        CountDownLatch pageLoaded = new CountDownLatch(1), releaseReading = new CountDownLatch(1);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object page = repositoryAnswer.answer(invocation);
            pageLoaded.countDown();
            assertTrue(releaseReading.await(10, TimeUnit.SECONDS), "Pending centers reading was not released");
            assertEquals(originalCount, jdbcTemplate.queryForObject(countSql, Long.class));
            return page;
        }).doAnswer(repositoryAnswer).when(sportsCenterRepository).findAllByApprovedFalse(any(Pageable.class));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<Page<PendingSportsCenterResponse>> reading = executor.submit(
                    () -> adminSportsCenterService.getPendingCenters(0, pageSize));
            try {
                assertTrue(pageLoaded.await(5, TimeUnit.SECONDS), "Pending centers page was not loaded");
                assertDoesNotThrow(() -> adminSportsCenterService.approve(id1, 0L, adminId));
                assertEquals(updatedCount, jdbcTemplate.queryForObject(countSql, Long.class));
            } finally {
                releaseReading.countDown();
            }
            Page<PendingSportsCenterResponse> page = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
            assertEquals(originalIds, page.map(PendingSportsCenterResponse::id).getContent());
            assertEquals(originalCount, page.getTotalElements());
            assertEquals(originalPages, page.getTotalPages());
        }

        Page<PendingSportsCenterResponse> latest = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, pageSize));
        assertEquals(updatedIds, latest.map(PendingSportsCenterResponse::id).getContent());
        assertEquals(updatedCount, latest.getTotalElements());
        assertEquals(updatedPages, latest.getTotalPages());
    }
}
