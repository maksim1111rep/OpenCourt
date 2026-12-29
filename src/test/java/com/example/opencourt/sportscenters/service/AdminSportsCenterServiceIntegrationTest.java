package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.response.AdminSportsCenterResponse;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static com.example.opencourt.cities.CityFixtures.moscowResponse;
import static com.example.opencourt.cities.CityFixtures.saintPetersburgId;
import static com.example.opencourt.cities.CityFixtures.saintPetersburgResponse;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    private SportsCenterRepository sportsCenterRepository;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE sports_center, app_users CASCADE");
    }

    @Test
    public void shouldExcludeApprovedCentersWhenGettingPendingCenters() {
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID();
        String name1 = "Center B", address1 = "Lenina 1", phone1 = "+79001234567";
        String name2 = "Center A", address2 = "Nevsky 1", phone2 = "+79001234568";
        Long ownerId = jdbcTemplate.queryForObject("""
                INSERT INTO app_users (username, password_hash) VALUES ('owner1', 'encoded-password') RETURNING id
                """, Long.class);
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city_id, address, phone, approved, owner_id)
                VALUES (?, ?, ?, ?, ?, false, ?),
                       (?, ?, ?, ?, ?, true, NULL)
                """, id1, name1, moscowId(), address1, phone1, ownerId,
                id2, name2, saintPetersburgId(), address2, phone2);
        List<PendingSportsCenterResponse> expectedContent = List.of(
                new PendingSportsCenterResponse(id1, name1, moscowResponse(), address1, phone1, ownerId));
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
        String address1 = "Lenina 1", phone1 = "+79001234567";
        String address2 = "Nevsky 1", phone2 = "+79001234568";
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city_id, address, phone, approved)
                VALUES (?, ?, ?, ?, ?, false),
                       (?, ?, ?, ?, ?, false)
                """, id2, name, saintPetersburgId(), address2, phone2, id1, name, moscowId(), address1, phone1);
        List<PendingSportsCenterResponse> expectedContent = List.of(
                new PendingSportsCenterResponse(id1, name, moscowResponse(), address1, phone1, null),
                new PendingSportsCenterResponse(id2, name, saintPetersburgResponse(), address2, phone2, null));

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, 10));

        assertEquals(expectedContent, result.getContent());
    }

    @Test
    public void shouldReturnRequestedPagesWhenPendingCentersExceedPageSize() {
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID(), id3 = UUID.randomUUID();
        String name1 = "Center C", address1 = "Lenina 3", phone1 = "+79001234567";
        String name2 = "Center A", address2 = "Nevsky 1", phone2 = "+79001234568";
        String name3 = "Center B", address3 = "Lenina 2", phone3 = "+79001234569";
        int pageSize = 2, expectedTotalPages = 2;
        long expectedTotalElements = 3;
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city_id, address, phone, approved)
                VALUES (?, ?, ?, ?, ?, false),
                       (?, ?, ?, ?, ?, false),
                       (?, ?, ?, ?, ?, false)
                """, id1, name1, moscowId(), address1, phone1, id2, name2, saintPetersburgId(), address2, phone2,
                id3, name3, moscowId(), address3, phone3);
        List<PendingSportsCenterResponse> expectedFirstContent = List.of(
                new PendingSportsCenterResponse(id2, name2, saintPetersburgResponse(), address2, phone2, null),
                new PendingSportsCenterResponse(id3, name3, moscowResponse(), address3, phone3, null));
        List<PendingSportsCenterResponse> expectedSecondContent = List.of(
                new PendingSportsCenterResponse(id1, name1, moscowResponse(), address1, phone1, null));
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
        String name = "Center", address = "Lenina 1", phone = "+79001234567";
        jdbcTemplate.update("""
                INSERT INTO sports_center (id, name, city_id, address, phone, approved)
                VALUES (?, ?, ?, ?, ?, true)
                """, id, name, moscowId(), address, phone);
        List<PendingSportsCenterResponse> expectedContent = List.of();
        long expectedTotalElements = 0;
        int expectedTotalPages = 0;

        Page<PendingSportsCenterResponse> result = assertDoesNotThrow(
                () -> adminSportsCenterService.getPendingCenters(0, 10));

        assertEquals(expectedContent, result.getContent());
        assertEquals(expectedTotalElements, result.getTotalElements());
        assertEquals(expectedTotalPages, result.getTotalPages());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldReturnFullResponseWhenSportsCenterExists(boolean approved) {
        AdminSportsCenterResponse expectedResponse = sportsCenterWithCourtsAndPhotos(approved);
        UUID sportsCenterId = expectedResponse.id();
        Long expectedVersion = expectedResponse.version();

        AdminSportsCenterResponse result = assertDoesNotThrow(() -> adminSportsCenterService.get(sportsCenterId));

        assertEquals(expectedResponse, result);
        assertEquals(expectedVersion, jdbcTemplate.queryForObject(
                "SELECT version FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
    }

    @Test
    public void shouldPersistApprovalAndIncrementVersion() {
        Long userId = headAdmin();
        SportsCenter center = sportsCenter(userId, false);
        CenterState expectedState = new CenterState(center.version() + 1, true, userId,
                "Center", moscowId(), "Lenina 1", "+79001234567");

        assertDoesNotThrow(() -> adminSportsCenterService.approve(center.id(), center.version(), userId));

        assertEquals(expectedState, centerState(center.id()));
    }

    @Test
    public void shouldPreserveVersionWhenApprovingAlreadyApprovedCenter() {
        Long userId = headAdmin();
        SportsCenter center = sportsCenter(userId, true);
        CenterState expectedState = new CenterState(center.version(), true, userId,
                "Center", moscowId(), "Lenina 1", "+79001234567");

        assertDoesNotThrow(() -> adminSportsCenterService.approve(center.id(), center.version(), userId));

        assertEquals(expectedState, centerState(center.id()));
    }

    private AdminSportsCenterResponse sportsCenterWithCourtsAndPhotos(boolean approved) {
        Long ownerId = appUserRepository.save(new AppUserEntity("owner", "encoded-password")).getId();
        String name = "Center", address = "Lenina 1", phone = "+79001234567";
        SportsCenterEntity sportsCenter = new SportsCenterEntity(name, moscowEntity(), address, phone);
        sportsCenter.setOwnerId(ownerId);
        if (approved) {
            sportsCenter.approve();
        }

        LocalTime startTime = LocalTime.of(9, 0), endTime = LocalTime.of(18, 0);
        DayScheduleEntity monday = new DayScheduleEntity(sportsCenter, DayOfWeek.MONDAY, DayType.WORK_DAY);
        TimeRangeEntity timeRange = new TimeRangeEntity(monday, startTime, endTime);
        monday.addTimeRange(timeRange);
        sportsCenter.addDaySchedule(monday);
        Map<DayOfWeek, DayScheduleEntity> dayEntities = new HashMap<>();
        dayEntities.put(DayOfWeek.MONDAY, monday);
        for (DayOfWeek day : DayOfWeek.values()) {
            if (day == DayOfWeek.MONDAY) {
                continue;
            }
            DayType dayType = day == DayOfWeek.TUESDAY ? DayType.OPEN_24_HOURS : DayType.DAY_OFF;
            DayScheduleEntity daySchedule = new DayScheduleEntity(sportsCenter, day, dayType);
            dayEntities.put(day, daySchedule);
            sportsCenter.addDaySchedule(daySchedule);
        }

        String courtName1 = "Court 1";
        Short courtPosition1 = 1, courtHeight1 = 305;
        CourtType courtType1 = CourtType.INDOOR;
        CourtConfiguration courtConfiguration1 = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial1 = CourtMaterial.WOOD;
        Boolean courtLighting1 = true;
        CourtMarking courtMarking1 = CourtMarking.BASKETBALL_ONLY;
        CourtEntity court1 = new CourtEntity(sportsCenter, courtName1, courtPosition1, courtType1, courtConfiguration1,
                courtMaterial1, courtLighting1, courtHeight1, courtMarking1);
        String photoName1 = "photo1.jpg", mimeType1 = "image/jpeg";
        Long sizeBytes1 = 1_024L;
        Short photoPosition = 1;
        PhotoEntity photo1 = new PhotoEntity(court1, photoName1, mimeType1, sizeBytes1, photoPosition);
        court1.addPhoto(photo1);
        sportsCenter.addCourt(court1);

        String courtName2 = "Court 2";
        Short courtPosition2 = 2, courtHeight2 = 295;
        CourtType courtType2 = CourtType.OUTDOOR;
        CourtConfiguration courtConfiguration2 = CourtConfiguration.ONE_HOOP;
        CourtMaterial courtMaterial2 = CourtMaterial.RUBBER;
        Boolean courtLighting2 = false;
        CourtMarking courtMarking2 = CourtMarking.MULTI_SPORT;
        CourtEntity court2 = new CourtEntity(sportsCenter, courtName2, courtPosition2, courtType2, courtConfiguration2,
                courtMaterial2, courtLighting2, courtHeight2, courtMarking2);
        String photoName2 = "photo2.png", mimeType2 = "image/png";
        Long sizeBytes2 = 2_048L;
        PhotoEntity photo2 = new PhotoEntity(court2, photoName2, mimeType2, sizeBytes2, photoPosition);
        court2.addPhoto(photo2);
        sportsCenter.addCourt(court2);

        sportsCenterRepository.save(sportsCenter);
        UUID sportsCenterId = sportsCenter.getId();
        Long expectedVersion = sportsCenter.getVersion();

        TimeRange expectedTimeRange = new TimeRange(timeRange.getId(), startTime, endTime);
        DaySchedule expectedMonday = new DayScheduleWorkDay(monday.getId(), List.of(expectedTimeRange));
        WeekSchedule expectedWeekSchedule = new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, expectedMonday,
                DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(dayEntities.get(DayOfWeek.TUESDAY).getId()),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(dayEntities.get(DayOfWeek.WEDNESDAY).getId()),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(dayEntities.get(DayOfWeek.THURSDAY).getId()),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(dayEntities.get(DayOfWeek.FRIDAY).getId()),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(dayEntities.get(DayOfWeek.SATURDAY).getId()),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(dayEntities.get(DayOfWeek.SUNDAY).getId())));
        Photo expectedPhoto1 = new Photo(photo1.getId(), photoName1, mimeType1, sizeBytes1, photoPosition);
        Court expectedCourt1 = new Court(court1.getId(), courtName1, courtPosition1, courtType1, courtConfiguration1,
                courtMaterial1, courtLighting1, courtHeight1, courtMarking1, List.of(expectedPhoto1));

        Photo expectedPhoto2 = new Photo(photo2.getId(), photoName2, mimeType2, sizeBytes2, photoPosition);
        Court expectedCourt2 = new Court(court2.getId(), courtName2, courtPosition2, courtType2, courtConfiguration2,
                courtMaterial2, courtLighting2, courtHeight2, courtMarking2, List.of(expectedPhoto2));
        List<Court> expectedCourts = List.of(expectedCourt1, expectedCourt2);
        return new AdminSportsCenterResponse(sportsCenterId, expectedVersion,
                approved, ownerId, name, moscowResponse(), address, expectedWeekSchedule, phone, expectedCourts);
    }

    private Long headAdmin() {
        AppUserEntity user = new AppUserEntity("admin", "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        return appUserRepository.save(user).getId();
    }

    private SportsCenter sportsCenter(Long ownerId, boolean approved) {
        SportsCenterEntity center = new SportsCenterEntity("Center", moscowEntity(), "Lenina 1", "+79001234567");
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
                "Center", moscow(), "Lenina 1", new WeekSchedule(schedule), "+79001234567", List.of());
    }

    private CenterState centerState(UUID centerId) {
        return jdbcTemplate.queryForObject("""
                SELECT version, approved, owner_id, name, city_id, address, phone
                FROM sports_center WHERE id = ?
                """, (row, rowNumber) -> new CenterState(row.getLong("version"), row.getBoolean("approved"),
                row.getLong("owner_id"), row.getString("name"), row.getObject("city_id", UUID.class),
                row.getString("address"), row.getString("phone")), centerId);
    }

    private record CenterState(long version, boolean approved, Long ownerId, String name,
                               UUID cityId, String address, String phone) {}
}
