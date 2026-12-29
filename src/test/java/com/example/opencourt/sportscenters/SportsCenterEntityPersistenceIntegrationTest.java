package com.example.opencourt.sportscenters;

import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
public class SportsCenterEntityPersistenceIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @PersistenceContext
    private EntityManager entityManager;

    private record PersistedTestData(
            UUID sportsCenterId,
            UUID workDayId,
            UUID timeRangeId,
            UUID courtId,
            UUID photoId,
            SportsCenterEntity savedSportsCenterEntity,
            DayScheduleEntity savedWorkDayEntity,
            TimeRangeEntity savedTimeRangeEntity,
            CourtEntity savedCourtEntity,
            PhotoEntity savedPhotoEntity
    ) {
    }

    private PersistedTestData fillDatabaseAndClearEntityManager() {
        // Создаю спортивный центр
        String nameCenter = "Center 1", addressCenter = "Lenina 1", phoneCenter = "+79123457890";
        SportsCenterEntity sportsCenter =
                new SportsCenterEntity(nameCenter, moscowEntity(), addressCenter, phoneCenter);

        // Создаю рабочий день для центра
        DayScheduleEntity workDay = new DayScheduleEntity(sportsCenter, DayOfWeek.MONDAY, DayType.WORK_DAY);
        sportsCenter.addDaySchedule(workDay);
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            // создаю оставшиеся, уже нерабочие дни
            if (dayOfWeek != DayOfWeek.MONDAY) {
                DayScheduleEntity daySchedule = new DayScheduleEntity(sportsCenter, dayOfWeek, DayType.DAY_OFF);
                sportsCenter.addDaySchedule(daySchedule);
            }
        }
        // добавляю время для рабочего дня
        TimeRangeEntity timeRange = new TimeRangeEntity(workDay, LocalTime.of(10, 0), LocalTime.of(20, 0));
        workDay.addTimeRange(timeRange);
        // создаю корт
        CourtEntity court = new CourtEntity(sportsCenter, "Court 1", (short) 1, CourtType.INDOOR,
                CourtConfiguration.ONE_HOOP, CourtMaterial.WOOD, Boolean.TRUE, (short) 305, CourtMarking.PARTIAL);
        sportsCenter.addCourt(court);
        // создаю фото
        PhotoEntity photo = new PhotoEntity(court, "photo", "image/jpeg", 20L, (short) 1);
        court.addPhoto(photo);

        entityManager.persist(sportsCenter);
        entityManager.flush();
        entityManager.clear();

        UUID sportsCenterId = sportsCenter.getId();
        UUID workDayId = workDay.getId();
        UUID timeRangeId = timeRange.getId();
        UUID courtId = court.getId();
        UUID photoId = photo.getId();
        return new PersistedTestData(sportsCenterId, workDayId, timeRangeId, courtId, photoId,
                sportsCenter, workDay, timeRange, court, photo);
    }

    @Test
    @Transactional
    public void shouldPersistAndLoadSportsCenterWithRelatedEntities() {
        PersistedTestData persistedTestData = fillDatabaseAndClearEntityManager();
        // Проверка равенства спортивного центра
        SportsCenterEntity savedSportsCenter = persistedTestData.savedSportsCenterEntity;
        SportsCenterEntity loadedSportsCenter = entityManager.find(
                SportsCenterEntity.class, persistedTestData.sportsCenterId);
        assertEquals(savedSportsCenter.getId(), loadedSportsCenter.getId());
        assertEquals(savedSportsCenter.getName(), loadedSportsCenter.getName());
        assertFalse(loadedSportsCenter.isApproved());
        CityEntity loadedCity = loadedSportsCenter.getCity();
        assertEquals(moscowId(), loadedCity.getId());
        assertEquals("Москва", loadedCity.getName());
        assertEquals("Москва", loadedCity.getRegion());
        assertEquals(13_010_112, loadedCity.getPopulation());

        // Проверка связи центра с расписанием и их равенство
        List<DayScheduleEntity> checkWeekSchedule = loadedSportsCenter.getWeekSchedule();
        assertEquals(7, checkWeekSchedule.size());
        DayScheduleEntity loadedDaySchedule = null;
        for (int i = 0; i < 7; i++) {
            if (checkWeekSchedule.get(i).getDayType() == DayType.WORK_DAY) {
                loadedDaySchedule = checkWeekSchedule.get(i);
                break;
            }
        }
        assertNotNull(loadedDaySchedule);
        DayScheduleEntity savedDaySchedule = persistedTestData.savedWorkDayEntity;
        assertEquals(savedDaySchedule.getId(), loadedDaySchedule.getId());
        assertEquals(loadedSportsCenter, loadedDaySchedule.getSportsCenter());
        assertEquals(savedDaySchedule.getDayOfWeek(), loadedDaySchedule.getDayOfWeek());

        // Проверка связи дня с временным отрезком и их равенство
        assertEquals(1, loadedDaySchedule.getTimeRanges().size());
        TimeRangeEntity loadedTimeRange = loadedDaySchedule.getTimeRanges().getFirst();
        TimeRangeEntity savedTimeRange = persistedTestData.savedTimeRangeEntity;
        assertEquals(savedTimeRange.getId(), loadedTimeRange.getId());
        assertEquals(loadedDaySchedule, loadedTimeRange.getDaySchedule());
        assertEquals(savedTimeRange.getStartTime(), loadedTimeRange.getStartTime());
        assertEquals(savedTimeRange.getEndTime(), loadedTimeRange.getEndTime());

        // Проверка связи центра с кортом и их равенство
        assertEquals(1, loadedSportsCenter.getCourts().size());
        CourtEntity loadedCourtEntity = loadedSportsCenter.getCourts().getFirst();
        CourtEntity savedCourtEntity = persistedTestData.savedCourtEntity;
        assertEquals(savedCourtEntity.getId(), loadedCourtEntity.getId());
        assertEquals(loadedSportsCenter, loadedCourtEntity.getSportsCenter());
        assertEquals(savedCourtEntity.getName(), loadedCourtEntity.getName());
        assertEquals(savedCourtEntity.getCourtConfiguration(), loadedCourtEntity.getCourtConfiguration());
        assertEquals(savedCourtEntity.getPosition(), loadedCourtEntity.getPosition());
        assertEquals(savedCourtEntity.getCourtLighting(), loadedCourtEntity.getCourtLighting());

        // Проверка связи корта с фотографией и их равенство
        assertEquals(1, loadedCourtEntity.getPhotos().size());
        PhotoEntity loadedPhotoEntity = loadedCourtEntity.getPhotos().getFirst();
        PhotoEntity savedPhotoEntity = persistedTestData.savedPhotoEntity;
        assertEquals(savedPhotoEntity.getId(), loadedPhotoEntity.getId());
        assertEquals(loadedCourtEntity, loadedPhotoEntity.getCourt());
        assertEquals(savedPhotoEntity.getName(), loadedPhotoEntity.getName());
        assertEquals(savedPhotoEntity.getPosition(), loadedPhotoEntity.getPosition());
    }

    @Test
    @Transactional
    public void shouldPersistApprovalWhenSportsCenterIsApproved() {
        PersistedTestData persistedTestData = fillDatabaseAndClearEntityManager();
        SportsCenterEntity sportsCenter = entityManager.find(SportsCenterEntity.class, persistedTestData.sportsCenterId);

        sportsCenter.approve();
        entityManager.flush();
        entityManager.clear();

        SportsCenterEntity loadedSportsCenter = entityManager.find(SportsCenterEntity.class,
                persistedTestData.sportsCenterId);
        assertTrue(loadedSportsCenter.isApproved());
    }

    @Test
    @Transactional
    public void shouldPersistAndDeleteSportsCenterWithRelatedEntities() {
        PersistedTestData persistedTestData = fillDatabaseAndClearEntityManager();
        SportsCenterEntity managedSportsCenter = entityManager.find(
                SportsCenterEntity.class, persistedTestData.sportsCenterId);
        entityManager.remove(managedSportsCenter);
        entityManager.flush();
        entityManager.clear();

        assertNull(entityManager.find(SportsCenterEntity.class, persistedTestData.sportsCenterId));
        assertNull(entityManager.find(DayScheduleEntity.class, persistedTestData.workDayId));
        assertNull(entityManager.find(TimeRangeEntity.class, persistedTestData.timeRangeId));
        assertNull(entityManager.find(CourtEntity.class, persistedTestData.courtId));
        assertNull(entityManager.find(PhotoEntity.class, persistedTestData.photoId));
        assertNotNull(entityManager.find(CityEntity.class, moscowId()));
    }
}
