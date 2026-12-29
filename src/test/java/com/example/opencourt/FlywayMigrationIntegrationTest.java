package com.example.opencourt;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
public class FlywayMigrationIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    PendingImageDeletionRepository pendingImageDeletionRepository;

    @Autowired
    PendingImageUploadRepository pendingImageUploadRepository;

    private void createCity(UUID id, String name, String region, Integer population) {
        jdbcTemplate.update("""
                INSERT INTO city (id, name, region, population)
                VALUES (?, ?, ?, ?)
                """, id, name, region, population);
    }

    private UUID createSportsCenter(String name, UUID cityId, String address, String phone) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                        INSERT INTO sports_center (id, name, city_id, address, phone)
                        VALUES (?, ?, ?, ?, ?)
                        """,
                id, name, cityId, address, phone
        );
        return id;
    }

    private UUID createDaySchedule(UUID sportsCenterId, String dayOfWeek, String dayType) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                        INSERT INTO day_schedule (id, sports_center_id, day_of_week, day_type)
                        VALUES (?, ?, ?, ?)
                        """,
                id, sportsCenterId, dayOfWeek, dayType
        );
        return id;
    }

    private UUID createTimeRange(UUID workDayId, LocalTime startTime, LocalTime endTime) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                        INSERT INTO time_ranges (id, work_day_id, start_time, end_time)
                        VALUES (?, ?, ?, ?)
                        """,
                id, workDayId, startTime, endTime
        );
        return id;
    }

    private UUID createCourt(UUID sportsCenterId, String name, int position, String courtType,
                             String courtConfiguration, String courtMaterial, Boolean courtLighting,
                             Integer courtHoopHeightCm, String courtMarking) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                        INSERT INTO courts (id, sports_center_id, name, position, court_type, court_configuration,
                                            court_material, court_lighting, court_hoop_height_cm, court_marking)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, sportsCenterId, name, position, courtType, courtConfiguration,
                courtMaterial, courtLighting, courtHoopHeightCm, courtMarking
        );
        return id;
    }

    private UUID createPhoto(UUID courtId, String name, String mimeType, long sizeBytes, int position) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                        INSERT INTO photos (id, court_id, name, mime_type, size_bytes, position)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                id, courtId, name, mimeType, sizeBytes, position
        );
        return id;
    }

    private void createPendingImageUpload(String imageKey) {
        jdbcTemplate.update(
                """
                        INSERT INTO pending_image_upload (loading_image_key)
                        VALUES (?)
                        """,
                imageKey
        );
    }

    private Long createAppUser(String username) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO app_users (username, password_hash)
                VALUES (?, 'password-hash')
                RETURNING id
                """, Long.class, username);
    }

    private void createAppUserRole(Long userId, String role) {
        jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, ?)", userId, role);
    }

    private int deleteAppUser(Long userId) {
        return jdbcTemplate.update("DELETE FROM app_users WHERE id = ?", userId);
    }

    private void deleteSportsCenter(UUID id) {
        jdbcTemplate.update("""
                DELETE FROM sports_center
                WHERE id = ?
                """, id);
    }

    private void deleteDaySchedule(UUID id) {
        jdbcTemplate.update("""
                DELETE FROM day_schedule
                WHERE id = ?
                """, id);
    }

    private void deleteCourt(UUID id) {
        jdbcTemplate.update("""
                DELETE FROM courts
                WHERE id = ?
                """, id);
    }

    @Test
    public void applicationShouldStartWithMigratedDatabase() {
        String expectedVersion = "17";
        String lastSuccessMigration = jdbcTemplate.queryForObject(
                """
                        WITH max_version_installed_rank AS (
                            SELECT MAX(installed_rank) AS max_installed_rank
                            FROM flyway_schema_history
                            WHERE SUCCESS = true AND version IS NOT NULL
                        )
                        SELECT version
                        FROM flyway_schema_history
                        WHERE installed_rank = (SELECT max_installed_rank FROM max_version_installed_rank)
                        """,
                String.class
        );
        assertNotNull(lastSuccessMigration);
        assertEquals(expectedVersion, lastSuccessMigration);
    }

    @Test
    public void shouldPopulateCityDirectoryWhenMigrationsApplied() {
        Integer expectedCityCount = 1109;
        UUID moscowId = UUID.fromString("0c5b2444-70a0-4932-980c-b4dc0d3f02b5");
        Map<String, Object> expectedMoscow = Map.of("id", moscowId, "name", "Москва", "region", "Москва",
                "population", 13_010_112);

        Integer cityCount = assertDoesNotThrow(() -> jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM city", Integer.class));
        Map<String, Object> moscow = assertDoesNotThrow(() -> jdbcTemplate.queryForMap(
                "SELECT id, name, region, population FROM city WHERE id = ?", moscowId));

        assertEquals(expectedCityCount, cityCount);
        assertEquals(expectedMoscow, moscow);
    }

    @Test
    @Transactional
    public void shouldCreateCityWhenFieldsAreValid() {
        UUID cityId = UUID.randomUUID();
        String cityName = "City";
        String region = "Region";
        Integer population = 1000;
        Map<String, Object> expectedCity = Map.of("id", cityId, "name", "City", "region", "Region",
                "population", 1000);

        assertDoesNotThrow(() -> createCity(cityId, cityName, region, population));
        Map<String, Object> city = assertDoesNotThrow(() -> jdbcTemplate.queryForMap(
                "SELECT id, name, region, population FROM city WHERE id = ?", cityId));

        assertEquals(expectedCity, city);
    }

    @Test
    @Transactional
    public void shouldAllowSameCityNameWhenIdsAndRegionsDiffer() {
        UUID firstCityId = UUID.randomUUID();
        UUID secondCityId = UUID.randomUUID();
        String cityName = "City";
        Integer expectedCityCount = 2;

        assertDoesNotThrow(() -> createCity(firstCityId, cityName, "Region 1", 1000));
        assertDoesNotThrow(() -> createCity(secondCityId, cityName, "Region 2", 2000));
        Integer cityCount = assertDoesNotThrow(() -> jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM city WHERE name = ? AND id IN (?, ?)", Integer.class,
                cityName, firstCityId, secondCityId));

        assertEquals(expectedCityCount, cityCount);
    }

    @Test
    @Transactional
    public void shouldRejectCityWhenIdAlreadyExists() {
        UUID cityId = UUID.randomUUID();
        createCity(cityId, "City 1", "Region 1", 1000);

        assertThrows(DataIntegrityViolationException.class, () -> createCity(cityId, "City 2", "Region 2", 2000));
    }

    @Test
    @Transactional
    public void shouldRejectCityWhenIdIsNull() {
        assertThrows(DataIntegrityViolationException.class, () -> createCity(null, "City", "Region", 1000));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   ", "\n", "\r", "\n\r\n"})
    @Transactional
    public void shouldRejectCityWhenNameIsNullOrBlank(String name) {
        UUID cityId = UUID.randomUUID();

        assertThrows(DataIntegrityViolationException.class, () -> createCity(cityId, name, "Region", 1000));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   ", "\n", "\r", "\n\r\n"})
    @Transactional
    public void shouldRejectCityWhenRegionIsNullOrBlank(String region) {
        UUID cityId = UUID.randomUUID();

        assertThrows(DataIntegrityViolationException.class, () -> createCity(cityId, "City", region, 1000));
    }

    @Test
    @Transactional
    public void shouldRejectCityWhenPopulationIsNull() {
        UUID cityId = UUID.randomUUID();

        assertThrows(DataIntegrityViolationException.class, () -> createCity(cityId, "City", "Region", null));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @Transactional
    public void shouldRejectCityWhenPopulationIsNotPositive(int population) {
        UUID cityId = UUID.randomUUID();

        assertThrows(DataIntegrityViolationException.class, () -> createCity(cityId, "City", "Region", population));
    }

    @Test
    @Transactional
    public void shouldStoreCityIdWhenSportsCenterReferencesExistingCity() {
        UUID expectedCityId = moscowId();
        UUID sportsCenterId = assertDoesNotThrow(
                () -> createSportsCenter("Center", expectedCityId, "Lenina 1", "+79001234567"));

        UUID storedCityId = assertDoesNotThrow(() -> jdbcTemplate.queryForObject(
                "SELECT city_id FROM sports_center WHERE id = ?", UUID.class, sportsCenterId));

        assertEquals(expectedCityId, storedCityId);
    }

    @Test
    @Transactional
    public void shouldRejectSportsCenterWhenCityIdIsNull() {
        assertThrows(DataIntegrityViolationException.class,
                () -> createSportsCenter("Center", null, "Lenina 1", "+79001234567"));
    }

    @Test
    @Transactional
    public void shouldRejectSportsCenterWhenCityDoesNotExist() {
        UUID unknownCityId = UUID.randomUUID();

        assertThrows(DataIntegrityViolationException.class,
                () -> createSportsCenter("Center", unknownCityId, "Lenina 1", "+79001234567"));
    }

    @Test
    @Transactional
    public void shouldDefaultAppUserVersionToZeroWhenVersionIsOmitted() {
        String username = "new_user";
        Long expectedVersion = 0L;

        assertDoesNotThrow(() -> createAppUser(username));

        Long version = jdbcTemplate.queryForObject(
                "SELECT version FROM app_users WHERE username = ?", Long.class, username);
        assertEquals(expectedVersion, version);
    }

    @Test
    public void shouldRejectAppUserWhenVersionIsNull() {
        String username = "null_version_user";

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO app_users (username, password_hash, version)
                VALUES (?, 'password-hash', NULL)
                """, username));
    }

    @Test
    public void shouldAllowUsernamesThatDifferByCase() {
        String username = "user1";
        String otherUsername = "User1";

        assertDoesNotThrow(() -> {
            createAppUser(username);
            createAppUser(otherUsername);
        });

        Integer expectedUserCount = 2;
        Integer userCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE username IN (?, ?)", Integer.class, username, otherUsername);
        assertEquals(expectedUserCount, userCount);
    }

    @Test
    public void shouldRejectDuplicateAppUsername() {
        String username = "duplicate_user";
        createAppUser(username);

        assertThrows(DataIntegrityViolationException.class, () -> createAppUser(username));
    }

    @Test
    public void shouldRejectAppUsernameShorterThanFiveCharacters() {
        String username = "user";

        assertThrows(DataIntegrityViolationException.class, () -> createAppUser(username));
    }

    @Test
    public void shouldRejectAppUsernameLongerThan32Characters() {
        String username = "u".repeat(33);

        assertThrows(DataIntegrityViolationException.class, () -> createAppUser(username));
    }

    @ParameterizedTest
    @MethodSource("validUsernames")
    @Transactional
    public void shouldPreserveAppUsernameWhenCharactersAreValid(String username) {
        Long userId = assertDoesNotThrow(() -> createAppUser(username));

        String savedUsername = jdbcTemplate.queryForObject(
                "SELECT username FROM app_users WHERE id = ?", String.class, userId);
        assertEquals(username, savedUsername);
    }

    @ParameterizedTest
    @ValueSource(strings = {"     ", "user name", "user\tname", "user\nname", "игрок", "user\u007F"})
    public void shouldRejectAppUsernameWhenCharactersAreInvalid(String username) {
        String expectedConstraint = "username_characters_check";
        Integer expectedUserCount = 0;

        DataIntegrityViolationException exception = assertThrows(
                DataIntegrityViolationException.class, () -> createAppUser(username));

        assertTrue(exception.getMostSpecificCause().getMessage().contains(expectedConstraint));
        Integer userCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE username = ?", Integer.class, username);
        assertEquals(expectedUserCount, userCount);
    }

    @ParameterizedTest
    @ValueSource(strings = {"     ", "user name", "user\tname", "user\nname", "игрок", "user\u007F"})
    public void shouldPreserveAppUsernameWhenUpdatedCharactersAreInvalid(String username) {
        String expectedUsername = "rename_user", expectedConstraint = "username_characters_check";
        Long userId = createAppUser(expectedUsername);

        try {
            DataIntegrityViolationException exception = assertThrows(DataIntegrityViolationException.class,
                    () -> jdbcTemplate.update("UPDATE app_users SET username = ? WHERE id = ?", username, userId));

            assertTrue(exception.getMostSpecificCause().getMessage().contains(expectedConstraint));
            String savedUsername = jdbcTemplate.queryForObject(
                    "SELECT username FROM app_users WHERE id = ?", String.class, userId);
            assertEquals(expectedUsername, savedUsername);
        } finally {
            deleteAppUser(userId);
        }
    }

    private static Stream<String> validUsernames() {
        return Stream.of("Aa1!~", "Aa1!~" + "u".repeat(27), "Dimon_1-fooo.bar", "User'1");
    }

    @Test
    @Transactional
    public void shouldDeleteAllRolesWhenAppUserIsDeleted() {
        Long userId = createAppUser("creator");
        createAppUserRole(userId, "USER");
        createAppUserRole(userId, "CENTER_CREATOR");
        Integer expectedDeletedUserCount = 1;
        Integer expectedRemainingRoleCount = 0;

        Integer deletedUserCount = assertDoesNotThrow(() -> deleteAppUser(userId));

        Integer remainingRoleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_users_role WHERE user_id = ?", Integer.class, userId);
        assertEquals(expectedDeletedUserCount, deletedUserCount);
        assertEquals(expectedRemainingRoleCount, remainingRoleCount);
    }

    @Test
    @Transactional
    public void shouldKeepOtherUsersRolesWhenAppUserIsDeleted() {
        Long deletedUserId = createAppUser("creator");
        Long remainingUserId = createAppUser("player");
        createAppUserRole(deletedUserId, "USER");
        createAppUserRole(remainingUserId, "USER");
        List<String> expectedRoles = List.of("USER");

        assertDoesNotThrow(() -> deleteAppUser(deletedUserId));

        List<String> remainingRoles = jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, remainingUserId);
        assertEquals(expectedRoles, remainingRoles);
    }

    @Test
    public void shouldRejectDuplicateSportsCenterAdminAssignment() {
        UUID sportsCenterId = createSportsCenter("Center", moscowId(), "Lenina 1", "+79001234567");
        Long userId = createAppUser("duplicate_admin");
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                sportsCenterId, userId);

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)", sportsCenterId, userId));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldRejectSportsCenterAdminAssignmentWhenReferencedEntityIsMissing(boolean missingCenter) {
        UUID sportsCenterId = missingCenter ? UUID.randomUUID()
                : createSportsCenter("Center", moscowId(), "Lenina 1", "+79001234567");
        Long userId = missingCenter ? createAppUser("missing_center_admin") : Long.MAX_VALUE;

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)", sportsCenterId, userId));
    }

    @Test
    @Transactional
    public void shouldDeleteOnlyRelatedAdminAssignmentsWhenSportsCenterIsDeleted() {
        UUID deletedCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234567");
        UUID remainingCenterId = createSportsCenter("Center 2", moscowId(), "Lenina 2", "+79001234568");
        Long adminId1 = createAppUser("center_admin1");
        Long adminId2 = createAppUser("center_admin2");
        jdbcTemplate.update("""
                INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?), (?, ?), (?, ?)
                """, deletedCenterId, adminId1, deletedCenterId, adminId2, remainingCenterId, adminId1);
        Integer expectedDeletedCenterAssignmentCount = 0;
        List<Long> expectedRemainingAdminIds = List.of(adminId1);

        assertDoesNotThrow(() -> deleteSportsCenter(deletedCenterId));

        Integer deletedCenterAssignmentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sports_center_admin WHERE sports_center_id = ?", Integer.class, deletedCenterId);
        List<Long> remainingAdminIds = jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, remainingCenterId);
        assertEquals(expectedDeletedCenterAssignmentCount, deletedCenterAssignmentCount);
        assertEquals(expectedRemainingAdminIds, remainingAdminIds);
    }

    @Test
    @Transactional
    public void shouldDeleteOnlyRelatedAdminAssignmentsWhenUserIsDeleted() {
        UUID sportsCenterId1 = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234567");
        UUID sportsCenterId2 = createSportsCenter("Center 2", moscowId(), "Lenina 2", "+79001234568");
        Long deletedUserId = createAppUser("deleted_admin");
        Long remainingUserId = createAppUser("remaining_admin");
        jdbcTemplate.update("""
                INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?), (?, ?), (?, ?)
                """, sportsCenterId1, deletedUserId, sportsCenterId2, deletedUserId, sportsCenterId1, remainingUserId);
        Integer expectedDeletedUserAssignmentCount = 0;
        List<UUID> expectedRemainingCenterIds = List.of(sportsCenterId1);

        assertDoesNotThrow(() -> deleteAppUser(deletedUserId));

        Integer deletedUserAssignmentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sports_center_admin WHERE user_id = ?", Integer.class, deletedUserId);
        List<UUID> remainingCenterIds = jdbcTemplate.queryForList(
                "SELECT sports_center_id FROM sports_center_admin WHERE user_id = ?", UUID.class, remainingUserId);
        assertEquals(expectedDeletedUserAssignmentCount, deletedUserAssignmentCount);
        assertEquals(expectedRemainingCenterIds, remainingCenterIds);
    }

    @Test
    public void shouldCreatePatchConstraintsAsInitiallyImmediateAndDeferrable() {
        Integer expectedConstraintCount = 3;
        Integer constraintCount = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM pg_constraint
                        WHERE contype = 'u'
                          AND condeferrable = true
                          AND condeferred = false
                          AND ((conname = 'unique_sports_center_id_and_court_position'
                                AND conrelid = 'courts'::regclass)
                            OR (conname = 'unique_court_id_and_position'
                                AND conrelid = 'photos'::regclass)
                            OR (conname = 'unique_sports_center_id_and_day_of_week'
                                AND conrelid = 'day_schedule'::regclass))
                        """,
                Integer.class
        );

        assertEquals(expectedConstraintCount, constraintCount);
    }

    @Test
    public void shouldRejectDuplicateDayOfWeekWithinSportsCenter() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");
        assertThrows(DataIntegrityViolationException.class, () -> createDaySchedule(
                sportsCenterId, "MONDAY", "DAY_OFF"));
    }

    @Test
    @Transactional
    public void shouldAllowReplacingDayScheduleWhenConstraintDeferred() {
        UUID sportsCenterId = createSportsCenter("Center", moscowId(), "Lenina 1", "+79001234589");
        UUID oldDayScheduleId = createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");
        UUID newDayScheduleId = UUID.randomUUID();

        assertDoesNotThrow(() -> {
            jdbcTemplate.execute("SET CONSTRAINTS unique_sports_center_id_and_day_of_week DEFERRED");
            jdbcTemplate.update(
                    """
                            INSERT INTO day_schedule (id, sports_center_id, day_of_week, day_type)
                            VALUES (?, ?, ?, ?)
                            """,
                    newDayScheduleId, sportsCenterId, "MONDAY", "DAY_OFF"
            );
            deleteDaySchedule(oldDayScheduleId);
            jdbcTemplate.execute("SET CONSTRAINTS unique_sports_center_id_and_day_of_week IMMEDIATE");
        });

        Integer expectedOldDayScheduleCount = 0;
        Integer expectedNewDayScheduleCount = 1;
        Integer oldDayScheduleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM day_schedule WHERE id = ?", Integer.class, oldDayScheduleId);
        Integer newDayScheduleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM day_schedule WHERE id = ?", Integer.class, newDayScheduleId);
        assertEquals(expectedOldDayScheduleCount, oldDayScheduleCount);
        assertEquals(expectedNewDayScheduleCount, newDayScheduleCount);
    }

    @Test
    public void shouldRejectDuplicatePositionWithinCourt() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        createCourt(sportsCenterId, "Court 1", 1, "INDOOR", "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        assertThrows(DataIntegrityViolationException.class, () -> createCourt(sportsCenterId, "Court 1",
                1, "OUTDOOR", "ONE_HOOP", "ASPHALT", null,
                300, "NONE"));
    }

    @Test
    public void shouldAllowSameDayOfWeekInDifferentSportsCenters() {
        UUID firstSportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID secondSportsCenterId = createSportsCenter("Center 2", moscowId(), "Lenina 2", "+79001234588");
        createDaySchedule(firstSportsCenterId, "MONDAY", "WORK_DAY");

        assertDoesNotThrow(() -> createDaySchedule(secondSportsCenterId, "MONDAY", "DAY_OFF"));
    }

    @Test
    public void shouldAllowSameCourtPositionInDifferentSportsCenters() {
        UUID firstSportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID secondSportsCenterId = createSportsCenter("Center 2", moscowId(), "Lenina 2", "+79001234588");
        createCourt(firstSportsCenterId, "Court 1", 1, "INDOOR", "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");

        assertDoesNotThrow(() -> createCourt(secondSportsCenterId, "Court 2",
                1, "OUTDOOR", "ONE_HOOP", "ASPHALT", null,
                300, "NONE"));
    }

    @Test
    @Transactional
    public void shouldAllowSwappingCourtPositionsWhenConstraintDeferred() {
        UUID sportsCenterId = createSportsCenter("Center", moscowId(), "Lenina 1", "+79001234589");
        UUID firstCourtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR",
                "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        UUID secondCourtId = createCourt(sportsCenterId, "Court 2", 2, "OUTDOOR",
                "ONE_HOOP", "ASPHALT", false, 300, "NONE");
        Short expectedFirstCourtPosition = 2;
        Short expectedSecondCourtPosition = 1;

        assertDoesNotThrow(() -> {
            jdbcTemplate.execute("SET CONSTRAINTS unique_sports_center_id_and_court_position DEFERRED");
            jdbcTemplate.update("UPDATE courts SET position = 2 WHERE id = ?", firstCourtId);
            jdbcTemplate.update("UPDATE courts SET position = 1 WHERE id = ?", secondCourtId);
            jdbcTemplate.execute("SET CONSTRAINTS unique_sports_center_id_and_court_position IMMEDIATE");
        });

        Short firstCourtPosition = jdbcTemplate.queryForObject(
                "SELECT position FROM courts WHERE id = ?", Short.class, firstCourtId);
        Short secondCourtPosition = jdbcTemplate.queryForObject(
                "SELECT position FROM courts WHERE id = ?", Short.class, secondCourtId);
        assertEquals(expectedFirstCourtPosition, firstCourtPosition);
        assertEquals(expectedSecondCourtPosition, secondCourtPosition);
    }

    @Test
    public void shouldRejectDuplicatePhotoNameAcrossCourts() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID firstCourtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR",
                "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        UUID secondCourtId = createCourt(sportsCenterId, "Court 2", 2, "OUTDOOR",
                "ONE_HOOP", "ASPHALT", false, 305, "NONE");
        String photoName = UUID.randomUUID() + ".jpg";
        createPhoto(firstCourtId, photoName, "image/jpeg", 1_024, 1);

        assertThrows(DataIntegrityViolationException.class, () -> createPhoto(
                secondCourtId, photoName, "image/jpeg", 2_048, 1));
    }

    @Test
    public void shouldRejectDuplicatePhotoPositionWithinCourt() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID courtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR", "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        createPhoto(courtId, UUID.randomUUID() + ".jpg", "image/jpeg", 1_024, 1);

        assertThrows(DataIntegrityViolationException.class, () -> createPhoto(
                courtId, UUID.randomUUID() + ".jpg", "image/png", 2_048, 1));
    }

    @Test
    public void shouldAllowSamePhotoPositionInDifferentCourts() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID firstCourtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR",
                "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        UUID secondCourtId = createCourt(sportsCenterId, "Court 2", 2, "OUTDOOR",
                "ONE_HOOP", "ASPHALT", false, 305, "NONE");
        createPhoto(firstCourtId, UUID.randomUUID() + ".jpg", "image/jpeg", 1_024, 1);

        assertDoesNotThrow(() -> createPhoto(secondCourtId, UUID.randomUUID() + ".jpg", "image/jpeg", 2_048, 1));
    }

    @Test
    @Transactional
    public void shouldAllowSwappingPhotoPositionsWhenConstraintDeferred() {
        UUID sportsCenterId = createSportsCenter("Center", moscowId(), "Lenina 1", "+79001234589");
        UUID courtId = createCourt(sportsCenterId, "Court", 1, "INDOOR",
                "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        UUID firstPhotoId = createPhoto(courtId, UUID.randomUUID() + ".jpg", "image/jpeg", 1_024, 1);
        UUID secondPhotoId = createPhoto(courtId, UUID.randomUUID() + ".png", "image/png", 2_048, 2);
        Short expectedFirstPhotoPosition = 2;
        Short expectedSecondPhotoPosition = 1;

        assertDoesNotThrow(() -> {
            jdbcTemplate.execute("SET CONSTRAINTS unique_court_id_and_position DEFERRED");
            jdbcTemplate.update("UPDATE photos SET position = 2 WHERE id = ?", firstPhotoId);
            jdbcTemplate.update("UPDATE photos SET position = 1 WHERE id = ?", secondPhotoId);
            jdbcTemplate.execute("SET CONSTRAINTS unique_court_id_and_position IMMEDIATE");
        });

        Short firstPhotoPosition = jdbcTemplate.queryForObject(
                "SELECT position FROM photos WHERE id = ?", Short.class, firstPhotoId);
        Short secondPhotoPosition = jdbcTemplate.queryForObject(
                "SELECT position FROM photos WHERE id = ?", Short.class, secondPhotoId);
        assertEquals(expectedFirstPhotoPosition, firstPhotoPosition);
        assertEquals(expectedSecondPhotoPosition, secondPhotoPosition);
    }

    @Test
    public void shouldDeleteDayScheduleWhenSportsCenterDeleted() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID dayScheduleId = createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");
        deleteSportsCenter(sportsCenterId);

        Integer countDaySchedules = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM day_schedule
                WHERE id = ?
                """, Integer.class, dayScheduleId);
        assertEquals(0, countDaySchedules);
    }

    @Test
    public void shouldDeleteTimeRangeWhenSportsCenterDeleted() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID workDayId = createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");
        UUID timeRangeId = createTimeRange(workDayId, LocalTime.ofSecondOfDay(1), LocalTime.ofSecondOfDay(100));
        deleteSportsCenter(sportsCenterId);

        Integer countRanges = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM time_ranges
                        WHERE id = ?
                        """, Integer.class, timeRangeId);
        assertEquals(0, countRanges);
    }

    @Test
    public void shouldDeleteTimeRangeWhenDayScheduleDeleted() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID workDayId = createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");
        UUID timeRangeId = createTimeRange(workDayId, LocalTime.of(9, 0), LocalTime.of(18, 0));
        deleteDaySchedule(workDayId);

        Integer countRanges = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM time_ranges
                        WHERE id = ?
                        """, Integer.class, timeRangeId);
        assertEquals(0, countRanges);
    }

    @Test
    public void shouldDeleteCourtWhenSportsCenterDeleted() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID courtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR", "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        deleteSportsCenter(sportsCenterId);

        Integer countCourts = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM courts
                WHERE id = ?
                """, Integer.class, courtId);
        assertEquals(0, countCourts);
    }

    @Test
    public void shouldDeletePhotoWhenCourtDeleted() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID courtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR", "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        UUID photoId = createPhoto(courtId, UUID.randomUUID() + ".jpg", "image/jpeg", 1_024, 1);
        deleteCourt(courtId);

        Integer countPhotos = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM photos
                WHERE id = ?
                """, Integer.class, photoId);
        assertEquals(0, countPhotos);
    }

    @Test
    public void shouldRejectTimeRangeWithStartAfterEnd() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID workDayId = createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");

        assertThrows(DataIntegrityViolationException.class, () -> createTimeRange(
                workDayId, LocalTime.of(18, 0), LocalTime.of(9, 0)));
    }

    @Test
    public void shouldRejectTimeRangeWithEqualStartAndEnd() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID workDayId = createDaySchedule(sportsCenterId, "MONDAY", "WORK_DAY");

        assertThrows(DataIntegrityViolationException.class, () -> createTimeRange(
                workDayId, LocalTime.NOON, LocalTime.NOON));
    }

    @Test
    public void shouldRejectDuplicatePendingImageUpload() {
        String imageKey = UUID.randomUUID().toString() + ".jpeg";
        createPendingImageUpload(imageKey);

        assertThrows(DataIntegrityViolationException.class, () -> createPendingImageUpload(imageKey));
    }

    @Test
    public void shouldKeepPendingImageDeletionWhenSportsCenterDeleted() {
        UUID sportsCenterId = createSportsCenter("Center 1", moscowId(), "Lenina 1", "+79001234589");
        UUID courtId = createCourt(sportsCenterId, "Court 1", 1, "INDOOR", "TWO_HOOPS", "WOOD", true, 305, "PARTIAL");
        String expectedImageKey = UUID.randomUUID() + ".jpg";
        UUID photoId = createPhoto(courtId, expectedImageKey, "image/jpeg", 1_024, 1);
        PendingImageDeletionEntity pendingImageDeletionEntity =
                pendingImageDeletionRepository.save(new PendingImageDeletionEntity(expectedImageKey));

        deleteSportsCenter(sportsCenterId);

        Integer expectedPhotoCount = 0;
        Integer photoCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM photos WHERE id = ?", Integer.class, photoId);
        assertEquals(expectedPhotoCount, photoCount);
        PendingImageDeletionEntity remainingDeletion = pendingImageDeletionRepository
                .findById(pendingImageDeletionEntity.getId()).orElseThrow();
        assertEquals(expectedImageKey, remainingDeletion.getImageKey());
        assertNotNull(remainingDeletion.getCreatedAt());
    }

    @Test
    public void shouldGenerateLongPendingImageUploadIdWhenIntegerRangeExceeded() {
        Long expectedPendingUploadId = 2_147_483_648L;
        String imageKey = UUID.randomUUID() + ".jpg";
        jdbcTemplate.execute("ALTER TABLE pending_image_upload ALTER COLUMN id RESTART WITH 2147483648");

        PendingImageUploadEntity pendingImageUploadEntity =
                pendingImageUploadRepository.save(new PendingImageUploadEntity(imageKey));

        assertEquals(expectedPendingUploadId, pendingImageUploadEntity.getId());
    }
}
