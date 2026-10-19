package com.example.opencourt.sportscenters.scheduling;

import com.example.opencourt.storage.StorageService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class PendingImageDeletionSchedulerIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @MockitoBean
    private StorageService storageService;

    @Autowired
    private PendingImageDeletionScheduler pendingImageDeletionScheduler;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @Transactional
    public void shouldDeleteUnreferencedImageAndPendingRecordWhenDeletionTaskIsStale() {
        String imageKey = "photo.jpg";
        Instant imageLastModificationTime = Instant.now();
        Integer expectedPendingDeletionCount = 0;
        jdbcTemplate.update(
                """
                        INSERT INTO pending_image_deletion (image_key, created_at)
                        VALUES (?, CURRENT_TIMESTAMP - INTERVAL '11 minutes')
                        """,
                imageKey
        );

        when(storageService.getLastModificationTime(imageKey))
                .thenReturn(Optional.of(imageLastModificationTime));

        assertDoesNotThrow(() -> pendingImageDeletionScheduler.run());
        entityManager.flush();

        Integer pendingDeletionCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pending_image_deletion
                WHERE image_key = ?
                """, Integer.class, imageKey);
        assertEquals(expectedPendingDeletionCount, pendingDeletionCount);
        verify(storageService).getLastModificationTime(imageKey);
        verify(storageService).delete(imageKey);
    }
}
