package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.saintPetersburg;
import static com.example.opencourt.cities.CityFixtures.saintPetersburgId;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
public class SportsCenterEntitySynchronizerIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer;

    @PersistenceContext
    private EntityManager entityManager;

    private record TestFixture(SportsCenterEntity sportsCenter, DayScheduleEntity monday,
                               CourtEntity retainedCourt, CourtEntity deletedCourt,
                               PhotoEntity removedPhoto, PhotoEntity deletedCourtPhoto) {
    }

    @Test
    @Transactional
    public void shouldSynchronizeAndPersistCompleteSportsCenterGraph() {
        TestFixture fixture = testFixture();
        entityManager.persist(fixture.sportsCenter());
        entityManager.flush();
        UUID sportsCenterId = fixture.sportsCenter().getId();
        UUID oldMondayId = fixture.monday().getId();
        UUID retainedCourtId = fixture.retainedCourt().getId();
        UUID deletedCourtId = fixture.deletedCourt().getId();
        UUID removedPhotoId = fixture.removedPhoto().getId();
        UUID deletedCourtPhotoId = fixture.deletedCourtPhoto().getId();
        entityManager.clear();
        deferSynchronizationConstraints();

        SportsCenterEntity currentEntity = entityManager.find(SportsCenterEntity.class, sportsCenterId);
        UUID updatedCityId = saintPetersburgId();
        String updatedCityName = "Санкт-Петербург";
        City updatedCity = saintPetersburg();
        SportsCenter plannedSportsCenter = plannedSportsCenter(currentEntity, retainedCourtId, updatedCity);
        Set<String> expectedImageKeys = Set.of("removed.jpg", "deleted-court.jpg");

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));
        entityManager.flush();
        entityManager.clear();

        assertEquals(expectedImageKeys.size(), imageKeysToDelete.size());
        assertEquals(expectedImageKeys, Set.copyOf(imageKeysToDelete));
        SportsCenterEntity loadedEntity = entityManager.find(SportsCenterEntity.class, sportsCenterId);
        assertEquals("Updated Center", loadedEntity.getName());
        assertEquals(updatedCityId, loadedEntity.getCity().getId());
        assertEquals(updatedCityName, loadedEntity.getCity().getName());
        assertEquals("Nevsky 1", loadedEntity.getAddress());
        assertEquals("+79001234568", loadedEntity.getPhone());

        Map<DayOfWeek, DayScheduleEntity> scheduleByDay = scheduleByDay(loadedEntity);
        assertEquals(7, scheduleByDay.size());
        assertEquals(DayType.OPEN_24_HOURS, scheduleByDay.get(DayOfWeek.MONDAY).getDayType());
        assertNull(entityManager.find(DayScheduleEntity.class, oldMondayId));

        Map<UUID, CourtEntity> courtsById = courtsById(loadedEntity);
        assertEquals(2, courtsById.size());
        CourtEntity retainedCourt = courtsById.get(retainedCourtId);
        assertNotNull(retainedCourt);
        assertEquals("Updated Court", retainedCourt.getName());
        assertEquals(CourtType.OUTDOOR, retainedCourt.getCourtType());
        assertEquals(List.of(), retainedCourt.getPhotos());
        CourtEntity newCourt = loadedEntity.getCourts().stream()
                .filter(court -> !court.getId().equals(retainedCourtId)).findFirst().orElseThrow();
        assertEquals("New Court", newCourt.getName());
        assertEquals(1, newCourt.getPhotos().size());
        assertEquals("new.jpg", newCourt.getPhotos().getFirst().getName());
        assertNotNull(newCourt.getPhotos().getFirst().getId());

        assertNull(entityManager.find(CourtEntity.class, deletedCourtId));
        assertNull(entityManager.find(PhotoEntity.class, removedPhotoId));
        assertNull(entityManager.find(PhotoEntity.class, deletedCourtPhotoId));
    }

    private void deferSynchronizationConstraints() {
        entityManager.createNativeQuery("""
                SET CONSTRAINTS unique_sports_center_id_and_court_position,
                    unique_court_id_and_position,
                    unique_sports_center_id_and_day_of_week
                DEFERRED
                """).executeUpdate();
    }

    private static TestFixture testFixture() {
        SportsCenterEntity sportsCenter = new SportsCenterEntity(
                "Center", moscowEntity(), "Lenina 1", "+79001234567");
        DayScheduleEntity monday = new DayScheduleEntity(sportsCenter, DayOfWeek.MONDAY, DayType.DAY_OFF);
        sportsCenter.addDaySchedule(monday);
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            if (dayOfWeek != DayOfWeek.MONDAY) {
                sportsCenter.addDaySchedule(new DayScheduleEntity(sportsCenter, dayOfWeek, DayType.DAY_OFF));
            }
        }
        CourtEntity retainedCourt = courtEntity(sportsCenter, "Court 1", (short) 1);
        PhotoEntity removedPhoto = new PhotoEntity(retainedCourt, "removed.jpg", "image/jpeg", 100L, (short) 1);
        retainedCourt.addPhoto(removedPhoto);
        sportsCenter.addCourt(retainedCourt);
        CourtEntity deletedCourt = courtEntity(sportsCenter, "Court 2", (short) 2);
        PhotoEntity deletedCourtPhoto = new PhotoEntity(
                deletedCourt, "deleted-court.jpg", "image/jpeg", 200L, (short) 1);
        deletedCourt.addPhoto(deletedCourtPhoto);
        sportsCenter.addCourt(deletedCourt);
        return new TestFixture(sportsCenter, monday, retainedCourt, deletedCourt, removedPhoto, deletedCourtPhoto);
    }

    private static SportsCenter plannedSportsCenter(SportsCenterEntity currentEntity, UUID retainedCourtId,
            City updatedCity) {
        Map<DayOfWeek, DaySchedule> schedule = new EnumMap<>(DayOfWeek.class);
        for (DayScheduleEntity day : currentEntity.getWeekSchedule()) {
            schedule.put(day.getDayOfWeek(), day.getDayOfWeek() == DayOfWeek.MONDAY
                    ? new DayScheduleOpen24Hours(null) : new DayScheduleDayOff(day.getId()));
        }
        Court retainedCourt = new Court(retainedCourtId, "Updated Court", (short) 1, CourtType.OUTDOOR,
                CourtConfiguration.ONE_HOOP, CourtMaterial.RUBBER, false, (short) 300,
                CourtMarking.MULTI_SPORT, List.of());
        Photo newPhoto = new Photo(null, "new.jpg", "image/jpeg", 300L, (short) 1);
        Court newCourt = new Court(null, "New Court", (short) 2, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, (short) 305,
                CourtMarking.BASKETBALL_ONLY, List.of(newPhoto));
        return new SportsCenter(currentEntity.getId(), currentEntity.getVersion(), false, currentEntity.getOwnerId(),
                "Updated Center", updatedCity, "Nevsky 1", new WeekSchedule(schedule), "+79001234568",
                List.of(retainedCourt, newCourt));
    }

    private static CourtEntity courtEntity(SportsCenterEntity sportsCenter, String name, short position) {
        return new CourtEntity(sportsCenter, name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY);
    }

    private static Map<DayOfWeek, DayScheduleEntity> scheduleByDay(SportsCenterEntity sportsCenter) {
        Map<DayOfWeek, DayScheduleEntity> scheduleByDay = new EnumMap<>(DayOfWeek.class);
        for (DayScheduleEntity day : sportsCenter.getWeekSchedule()) {
            scheduleByDay.put(day.getDayOfWeek(), day);
        }
        return scheduleByDay;
    }

    private static Map<UUID, CourtEntity> courtsById(SportsCenterEntity sportsCenter) {
        Map<UUID, CourtEntity> courtsById = new HashMap<>();
        for (CourtEntity court : sportsCenter.getCourts()) {
            courtsById.put(court.getId(), court);
        }
        return courtsById;
    }
}
