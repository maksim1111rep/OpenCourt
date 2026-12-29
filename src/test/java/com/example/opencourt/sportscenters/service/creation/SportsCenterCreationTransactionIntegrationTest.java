package com.example.opencourt.sportscenters.service.creation;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterCreationTransactionIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SportsCenterCreationTransaction sportsCenterCreationTransaction;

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
        City expectedCity = moscow();
        Map<String, Object> expectedData = Map.of("owner_id", creatorId, "name", "Center", "city_id", moscowId(),
                "address", "Lenina 1", "phone", "+79001234567", "approved", false);

        SportsCenter savedSportsCenter = assertDoesNotThrow(() -> sportsCenterCreationTransaction.create(sportsCenter));

        assertNotNull(savedSportsCenter.id());
        assertNotNull(savedSportsCenter.version());
        Map<String, Object> returnedData = Map.of("owner_id", savedSportsCenter.ownerId(),
                "name", savedSportsCenter.name(), "city_id", savedSportsCenter.city().id(),
                "address", savedSportsCenter.address(), "phone", savedSportsCenter.phone(),
                "approved", savedSportsCenter.approved());
        Map<String, Object> persistedData = jdbcTemplate.queryForMap("""
                SELECT owner_id, name, city_id, address, phone, approved
                FROM sports_center WHERE id = ?
                """, savedSportsCenter.id());
        assertEquals(expectedCity, savedSportsCenter.city());
        assertEquals(expectedData, returnedData);
        assertEquals(expectedData, persistedData);
        assertEquals(savedSportsCenter.version(), jdbcTemplate.queryForObject(
                "SELECT version FROM sports_center WHERE id = ?", Long.class, savedSportsCenter.id()));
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
        return new SportsCenter(null, null, false, creatorId, name, moscow(), "Lenina 1", weekSchedule,
                "+79001234567", List.of());
    }
}
