package com.example.opencourt.sportscenters.scheduling;

import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.storage.StorageService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class PendingImageCleanupSchedulerIntegrationTest {
    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @MockitoBean
    private StorageService storageService;

    @Autowired
    private PendingImageCleanupScheduler pendingImageCleanupScheduler;

    @Autowired
    private PendingImageUploadRepository pendingImageUploadRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @Transactional
    public void shouldDeletePendingImageUploadRecordWhenPhotoRecordAndImageExist() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now();
        PendingImageUploadEntity pendingImageUploadEntity =
                pendingImageUploadRepository.save(new PendingImageUploadEntity(imageKey));
        createPhoto(imageKey);

        when(storageService.getLastModificationTime(imageKey))
                .thenReturn(Optional.of(lastModificationTime));

        assertDoesNotThrow(() -> pendingImageCleanupScheduler.run());

        assertFalse(pendingImageUploadRepository.existsById(pendingImageUploadEntity.getId()));
        verify(storageService).getLastModificationTime(imageKey);
        verify(storageService, never()).delete(anyString());
    }

    @Test
    @Transactional
    public void shouldDeleteStaleUnreferencedImageAndPendingRecordWhenImageIsTooOld() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now().minus(Duration.ofMinutes(11));
        PendingImageUploadEntity pendingImageUploadEntity =
                pendingImageUploadRepository.save(new PendingImageUploadEntity(imageKey));

        when(storageService.getLastModificationTime(imageKey))
                .thenReturn(Optional.of(lastModificationTime));

        assertDoesNotThrow(() -> pendingImageCleanupScheduler.run());

        verify(storageService).delete(imageKey);
        assertFalse(pendingImageUploadRepository.existsById(pendingImageUploadEntity.getId()));
    }

    @Test
    @Transactional
    public void shouldKeepFreshUnreferencedImageAndPendingRecordWhenImageIsTooFresh() {
        String imageKey = "photo.jpg";
        Instant lastModificationTime = Instant.now().minus(Duration.ofMinutes(9));
        PendingImageUploadEntity pendingImageUploadEntity =
                pendingImageUploadRepository.save(new PendingImageUploadEntity(imageKey));

        when(storageService.getLastModificationTime(imageKey))
                .thenReturn(Optional.of(lastModificationTime));

        assertDoesNotThrow(() -> pendingImageCleanupScheduler.run());

        verify(storageService, never()).delete(anyString());
        assertTrue(pendingImageUploadRepository.existsById(pendingImageUploadEntity.getId()));
    }

    private void createPhoto(String imageKey) {
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Center", moscowEntity(), "Lenina 1", "+79001234589");
        CourtEntity court = new CourtEntity(sportsCenter, "Court", (short) 1, null, null, null, null, null, null);
        PhotoEntity photo = new PhotoEntity(court, imageKey, "image/jpeg", 1_024L, (short) 1);
        sportsCenter.addCourt(court);
        court.addPhoto(photo);
        entityManager.persist(sportsCenter);
    }
}
