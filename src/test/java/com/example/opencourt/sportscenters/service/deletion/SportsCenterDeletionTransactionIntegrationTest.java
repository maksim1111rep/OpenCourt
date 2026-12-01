package com.example.opencourt.sportscenters.service.deletion;

import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterDeletionTransactionIntegrationTest {

    @Autowired
    private AppUserRepository appUserRepository;

    private Long userId;

    @Autowired
    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @MockitoSpyBean
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Container
    @ServiceConnection
    private final static PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @BeforeEach
    void setUpUser() {
        AppUserEntity user = new AppUserEntity("admin-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        userId = appUserRepository.save(user).getId();
    }

    @Test
    public void shouldDeleteCenterWhenAllGood() {
        String name = "Center", city = "Moscow", address = "Lenina 1", phone = "+79001234567";
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity(name, city, address, phone);
        UUID id = sportsCenterRepository.save(sportsCenterEntity).getId();
        Long expectedVersion = sportsCenterEntity.getVersion();

        assertDoesNotThrow(() -> sportsCenterDeletionTransaction.delete(id, expectedVersion, userId));
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sports_center
                WHERE id = ?
                """, Integer.class, id));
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
    public void shouldRollbackPendingImageDeletionRecordsWhenDeletionFails() {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        CourtEntity courtEntity1 = new CourtEntity(sportsCenterEntity, "Court 1", (short) 1,
                CourtType.INDOOR, CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true,
                (short) 305, CourtMarking.PARTIAL);
        CourtEntity courtEntity2 = new CourtEntity(sportsCenterEntity, "Court 2", (short) 2,
                CourtType.OUTDOOR, CourtConfiguration.ONE_HOOP, CourtMaterial.ASPHALT, false,
                (short) 305, CourtMarking.BASKETBALL_ONLY);
        String imageKey1 = "photo1.jpg", imageKey2 = "photo2.png";
        PhotoEntity photoEntity1 = new PhotoEntity(courtEntity1, imageKey1, "image/jpeg", 1_024L, (short) 1);
        PhotoEntity photoEntity2 = new PhotoEntity(courtEntity2, imageKey2, "image/png", 2_048L, (short) 1);
        courtEntity1.addPhoto(photoEntity1);
        courtEntity2.addPhoto(photoEntity2);
        sportsCenterEntity.addCourt(courtEntity1);
        sportsCenterEntity.addCourt(courtEntity2);
        UUID sportsCenterId = sportsCenterRepository.save(sportsCenterEntity).getId();
        Long expectedVersion = sportsCenterEntity.getVersion();
        UUID courtId1 = courtEntity1.getId(), courtId2 = courtEntity2.getId();
        UUID photoId1 = photoEntity1.getId(), photoId2 = photoEntity2.getId();
        Integer expectedSportsCenterCount = 1;
        Integer expectedCourtCount = 2;
        Integer expectedPhotoCount = 2;
        Integer expectedPendingDeletionCountBeforeFailure = 2;
        Integer expectedPendingDeletionCountAfterRollback = 0;
        RuntimeException expectedException = new RuntimeException("Sports center deletion failed");
        Answer<?> originalAnswer =
                Mockito.mockingDetails(sportsCenterRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            originalAnswer.answer(invocation);
            entityManager.flush();
            Integer pendingDeletionCount = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)
                    FROM pending_image_deletion
                    WHERE image_key IN (?, ?)
                    """, Integer.class, imageKey1, imageKey2);
            assertEquals(expectedPendingDeletionCountBeforeFailure, pendingDeletionCount);
            throw expectedException;
        }).when(sportsCenterRepository).delete(any(SportsCenterEntity.class));

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, userId));

        assertSame(expectedException, actualException);
        Integer sportsCenterCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sports_center
                WHERE id = ?
                """, Integer.class, sportsCenterId);
        Integer courtCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM courts
                WHERE id IN (?, ?)
                """, Integer.class, courtId1, courtId2);
        Integer photoCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM photos
                WHERE id IN (?, ?)
                """, Integer.class, photoId1, photoId2);
        Integer pendingDeletionCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pending_image_deletion
                WHERE image_key IN (?, ?)
                """, Integer.class, imageKey1, imageKey2);
        assertEquals(expectedSportsCenterCount, sportsCenterCount);
        assertEquals(expectedCourtCount, courtCount);
        assertEquals(expectedPhotoCount, photoCount);
        assertEquals(expectedPendingDeletionCountAfterRollback, pendingDeletionCount);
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
}
