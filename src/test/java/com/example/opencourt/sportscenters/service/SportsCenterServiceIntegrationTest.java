package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.*;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class SportsCenterServiceIntegrationTest {

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private UserRoleService userRoleService;

    private Long userId;

    @Autowired
    private SportsCenterService sportsCenterService;

    @Autowired
    private SportsCenterRepository sportsCenterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @PersistenceContext
    EntityManager entityManager;

    @MockitoBean
    StorageService storageService;

    private record ExpectedTimeRange(LocalTime startTime, LocalTime endTime) {
    }

    private record ExpectedDaySchedule(
            Class<? extends DaySchedule> type,
            List<ExpectedTimeRange> timeRanges
    ) {
    }

    private record ExpectedCourt(String name, List<String> photoExtensions) {
    }

    private record CreateSportsCenterFixture(
            CreateSportsCenterRequest request,
            MultiValueMap<String, MultipartFile> files,
            Map<DayOfWeek, ExpectedDaySchedule> expectedWeekSchedule,
            List<ExpectedCourt> expectedCourts
    ) {
    }

    @BeforeEach
    void setUpUser() {
        AppUserEntity user = new AppUserEntity("admin-" + UUID.randomUUID().toString().substring(0, 8),
                "encoded-password");
        user.addRole(UserRole.HEAD_ADMIN);
        userId = appUserRepository.save(user).getId();
    }

    @Test
    public void shouldCreateSportsCenterWhenValidData() throws IOException {
        CreateSportsCenterFixture fixture = createValidFixture();
        Long ownerId = jdbcTemplate.queryForObject("""
                INSERT INTO app_users (username, password_hash) VALUES ('owner1', 'encoded-password') RETURNING id
                """, Long.class);
        jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, 'USER'), (?, 'CENTER_CREATOR')",
                ownerId, ownerId);

        SportsCenter sportsCenter = assertDoesNotThrow(
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertNotNull(sportsCenter.id());
        assertFalse(sportsCenter.approved());
        assertEquals(ownerId, sportsCenter.ownerId());
        assertEquals(ownerId, jdbcTemplate.queryForObject("SELECT owner_id FROM sports_center WHERE id = ?",
                Long.class, sportsCenter.id()));

        Map<DayOfWeek, DaySchedule> dayScheduleMap = sportsCenter.weekSchedule().schedule();
        for (Map.Entry<DayOfWeek, ExpectedDaySchedule> entry : fixture.expectedWeekSchedule().entrySet()) {
            ExpectedDaySchedule expectedDaySchedule = entry.getValue();
            DaySchedule actualDaySchedule = dayScheduleMap.get(entry.getKey());
            assertNotNull(actualDaySchedule);
            assertNotNull(actualDaySchedule.id());
            assertInstanceOf(expectedDaySchedule.type(), actualDaySchedule);

            List<ExpectedTimeRange> expectedTimeRanges = expectedDaySchedule.timeRanges();
            List<TimeRange> actualTimeRanges = actualDaySchedule.ranges();
            assertEquals(expectedTimeRanges.size(), actualTimeRanges.size());
            for (int i = 0; i < expectedTimeRanges.size(); i++) {
                ExpectedTimeRange expectedTimeRange = expectedTimeRanges.get(i);
                TimeRange actualTimeRange = actualTimeRanges.get(i);
                assertNotNull(actualTimeRange.id());
                assertEquals(expectedTimeRange.startTime(), actualTimeRange.startTime());
                assertEquals(expectedTimeRange.endTime(), actualTimeRange.endTime());
            }
        }

        List<Court> courts = sportsCenter.courts();
        List<ExpectedCourt> expectedCourts = fixture.expectedCourts();
        assertEquals(expectedCourts.size(), courts.size());
        Set<String> generatedPhotoNames = new HashSet<>();
        for (int i = 0; i < expectedCourts.size(); i++) {
            ExpectedCourt expectedCourt = expectedCourts.get(i);
            Court actualCourt = courts.get(i);
            assertNotNull(actualCourt.id());
            assertEquals(expectedCourt.name(), actualCourt.name());

            List<String> expectedPhotoExtensions = expectedCourt.photoExtensions();
            List<Photo> actualPhotos = actualCourt.photos();
            assertEquals(expectedPhotoExtensions.size(), actualPhotos.size());
            for (int j = 0; j < expectedPhotoExtensions.size(); j++) {
                Photo actualPhoto = actualPhotos.get(j);
                assertNotNull(actualPhoto.id());
                assertGeneratedPhotoName(actualPhoto.name(), expectedPhotoExtensions.get(j));
                assertTrue(generatedPhotoNames.add(actualPhoto.name()));
            }
        }

        SportsCenterEntity savedSportsCenter = entityManager.find(SportsCenterEntity.class, sportsCenter.id());
        assertNotNull(savedSportsCenter);
        assertFalse(savedSportsCenter.isApproved());
    }

    @Test
    public void shouldCompensatePhotosWhenCreatorRoleIsRevokedDuringUpload() throws IOException {
        CreateSportsCenterFixture fixture = createValidFixture();
        AppUserEntity creator = new AppUserEntity("user15", "encoded-password");
        creator.addRole(UserRole.CENTER_CREATOR);
        Long creatorId = appUserRepository.save(creator).getId();
        List<String> uploadedImageKeys = new ArrayList<>();
        int expectedUploadCount = 2;
        Integer expectedCenterCount = 0;
        Integer expectedPendingUploadCount = 0;
        Set<String> expectedRoles = Set.of("USER");
        doAnswer(invocation -> {
            uploadedImageKeys.add(invocation.getArgument(1, String.class));
            if (uploadedImageKeys.size() == expectedUploadCount) {
                userRoleService.removeRole(creatorId, UserRole.CENTER_CREATOR);
            }
            return null;
        }).when(storageService).upload(any(byte[].class), anyString(), anyString());

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files(), creatorId));

        assertEquals(expectedUploadCount, uploadedImageKeys.size());
        for (String imageKey : uploadedImageKeys) {
            verify(storageService).delete(imageKey);
            Integer pendingUploadCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM pending_image_upload WHERE loading_image_key = ?", Integer.class, imageKey);
            assertEquals(expectedPendingUploadCount, pendingUploadCount);
        }
        Integer centerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sports_center WHERE owner_id = ?", Integer.class, creatorId);
        Set<String> savedRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, creatorId));
        assertEquals(expectedCenterCount, centerCount);
        assertEquals(expectedRoles, savedRoles);
    }

    @Test
    public void shouldReturnSportsCenterWhenApproved() {
        String imageKey1 = "get-photo1.jpg", imageKey2 = "get-photo2.png";
        SportsCenterEntity sportsCenterEntity = createSportsCenterWithPhotos(imageKey1, imageKey2);
        UUID sportsCenterId = sportsCenterEntity.getId();
        sportsCenterEntity.approve();
        sportsCenterRepository.save(sportsCenterEntity);

        Optional<SportsCenter> optionalSportsCenter = assertDoesNotThrow(() -> sportsCenterService.get(sportsCenterId));
        assertTrue(optionalSportsCenter.isPresent());
        SportsCenter sportsCenter = optionalSportsCenter.get();
        assertEquals(sportsCenterId, sportsCenter.id());
        assertTrue(sportsCenter.approved());
        assertEquals(sportsCenterEntity.getName(), sportsCenter.name());
        assertEquals(DayOfWeek.values().length, sportsCenter.weekSchedule().schedule().size());
        DaySchedule mondaySchedule = sportsCenter.weekSchedule().schedule().get(DayOfWeek.MONDAY);
        assertInstanceOf(DayScheduleWorkDay.class, mondaySchedule);
        assertEquals(1, mondaySchedule.ranges().size());
        assertEquals(1, sportsCenter.courts().size());
        assertEquals(2, sportsCenter.courts().getFirst().photos().size());
    }

    @Test
    public void shouldReturnEmptyWhenSportsCenterIsPending() {
        SportsCenterEntity pendingCenter = createSportsCenterWithPhotos("get-pending1.jpg", "get-pending2.png");

        Optional<SportsCenter> result = assertDoesNotThrow(() -> sportsCenterService.get(pendingCenter.getId()));

        assertTrue(result.isEmpty());
    }

    @Test
    public void shouldRecognizeEveryAssignedSportsCenterAdmin() {
        SportsCenterEntity sportsCenter = createSportsCenter();
        Long adminId1 = createAppUser("admin1");
        Long adminId2 = createAppUser("admin2");
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?), (?, ?)",
                sportsCenter.getId(), adminId1, sportsCenter.getId(), adminId2);

        boolean isAdmin1 = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenter.getId(), adminId1));
        boolean isAdmin2 = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenter.getId(), adminId2));

        assertTrue(isAdmin1);
        assertTrue(isAdmin2);
    }

    @Test
    public void shouldRecognizeAdminOnlyForAssignedSportsCenters() {
        SportsCenterEntity sportsCenter1 = createSportsCenter();
        SportsCenterEntity sportsCenter2 = createSportsCenter();
        SportsCenterEntity otherSportsCenter = createSportsCenter();
        Long adminId = createAppUser("shared_admin");
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?), (?, ?)",
                sportsCenter1.getId(), adminId, sportsCenter2.getId(), adminId);

        boolean isAdmin1 = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenter1.getId(), adminId));
        boolean isAdmin2 = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenter2.getId(), adminId));
        boolean isAdminOfOtherCenter =
                assertDoesNotThrow(() -> sportsCenterService.isAdmin(otherSportsCenter.getId(), adminId));

        assertTrue(isAdmin1);
        assertTrue(isAdmin2);
        assertFalse(isAdminOfOtherCenter);
    }

    @ParameterizedTest
    @CsvSource({"false, false", "false, true", "true, false", "true, true"})
    public void shouldRecognizeAdminRegardlessOfApprovalAndOwnership(boolean approved, boolean hasOwner) {
        SportsCenterEntity sportsCenter = createSportsCenter();
        Long adminId = createAppUser("admin_" + approved + "_" + hasOwner);
        if (approved) {
            sportsCenter.approve();
        }
        if (hasOwner) {
            sportsCenter.setOwnerId(createAppUser("owner_" + approved + "_" + hasOwner));
        }
        sportsCenterRepository.save(sportsCenter);
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                sportsCenter.getId(), adminId);

        boolean isAdmin = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenter.getId(), adminId));

        assertTrue(isAdmin);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldReturnPersistedOwnerIdRegardlessOfApproval(boolean approved) {
        Long expectedOwnerId = createAppUser("get_owner_" + approved);
        SportsCenterEntity sportsCenter = createSportsCenter();
        sportsCenter.setOwnerId(expectedOwnerId);
        if (approved) {
            sportsCenter.approve();
        }
        sportsCenterRepository.save(sportsCenter);

        Long ownerId = assertDoesNotThrow(() -> sportsCenterService.getOwnerId(sportsCenter.getId()));

        assertEquals(expectedOwnerId, ownerId);
    }

    @Test
    public void shouldReturnNullOwnerIdWhenPersistedSportsCenterHasNoOwner() {
        SportsCenterEntity sportsCenter = createSportsCenter();

        Long ownerId = assertDoesNotThrow(() -> sportsCenterService.getOwnerId(sportsCenter.getId()));

        assertNull(ownerId);
    }

    @Test
    public void shouldThrowNotFoundWhenGettingOwnerOfMissingSportsCenter() {
        UUID sportsCenterId = UUID.randomUUID();

        assertThrows(SportsCenterNotFoundException.class, () -> sportsCenterService.getOwnerId(sportsCenterId));
    }

    @Test
    public void shouldReturnPersistedSportsCenterWhenApprovedCenterIsPatched() throws IOException {
        String updatedCenterName = "Updated Center", updatedCourtName = "Updated Court", newCourtName = "New Court";
        String retainedImageKey = "retained-photo.jpg", deletedImageKey = "deleted-photo.png";
        String existingCourtPhotoMimeType = "image/jpeg", newCourtPhotoMimeType = "image/png";
        SportsCenterEntity originalEntity = createSportsCenterWithPhotos(retainedImageKey, deletedImageKey);
        originalEntity.approve();
        originalEntity = sportsCenterRepository.save(originalEntity);
        UUID sportsCenterId = originalEntity.getId();
        long originalVersion = originalEntity.getVersion();
        CourtEntity originalCourt = originalEntity.getCourts().getFirst();
        UUID originalCourtId = originalCourt.getId();
        UUID retainedPhotoId = originalCourt.getPhotos().getFirst().getId();
        UUID deletedPhotoId = originalCourt.getPhotos().get(1).getId();
        UUID existingCourtPhotoTempId = UUID.randomUUID();
        UUID newCourtPhotoTempId = UUID.randomUUID();
        byte[] existingCourtPhotoBytes = new ClassPathResource("images/image_bytes_validator_test.jpg")
                .getContentAsByteArray();
        byte[] newCourtPhotoBytes = new ClassPathResource("images/image_bytes_validator_test.png")
                .getContentAsByteArray();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        files.add(existingCourtPhotoTempId.toString(), new MockMultipartFile(existingCourtPhotoTempId.toString(),
                "photo1.jpg", existingCourtPhotoMimeType, existingCourtPhotoBytes));
        files.add(newCourtPhotoTempId.toString(), new MockMultipartFile(newCourtPhotoTempId.toString(),
                "photo2.png", newCourtPhotoMimeType, newCourtPhotoBytes));

        PatchPhotoRequest retainedPhoto = new PatchPhotoRequest();
        retainedPhoto.setId(retainedPhotoId);
        retainedPhoto.setPosition((short) 1);
        PatchPhotoRequest newExistingCourtPhoto = new PatchPhotoRequest();
        newExistingCourtPhoto.setTempId(existingCourtPhotoTempId);
        newExistingCourtPhoto.setPosition((short) 2);
        UpdateCourtRequest updateCourt = new UpdateCourtRequest();
        updateCourt.setId(originalCourtId);
        updateCourt.setName(updatedCourtName);
        updateCourt.setPhotos(List.of(retainedPhoto, newExistingCourtPhoto));
        CreateCourtRequest newCourt = new CreateCourtRequest(newCourtName, (short) 2, null, null, null, null,
                null, null, List.of(new CreatePhotoRequest(newCourtPhotoTempId, (short) 1)));
        PatchCourtsRequest courts = new PatchCourtsRequest();
        courts.setUpdate(List.of(updateCourt));
        courts.setCreate(List.of(newCourt));
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(updatedCenterName);
        request.setCourts(courts);

        SportsCenter result = assertDoesNotThrow(() -> sportsCenterService.patch(sportsCenterId, request, files,
                originalVersion, userId));

        assertEquals(sportsCenterId, result.id());
        assertTrue(result.approved());
        assertEquals(updatedCenterName, result.name());
        assertTrue(result.version() > originalVersion);
        assertEquals(2, result.courts().size());
        Court updatedCourt = result.courts().get(0);
        Court createdCourt = result.courts().get(1);
        assertEquals(originalCourtId, updatedCourt.id());
        assertEquals(updatedCourtName, updatedCourt.name());
        assertNotNull(createdCourt.id());
        assertEquals(newCourtName, createdCourt.name());
        assertEquals(2, updatedCourt.photos().size());
        assertEquals(retainedPhotoId, updatedCourt.photos().get(0).id());
        assertEquals(retainedImageKey, updatedCourt.photos().get(0).name());
        Photo addedExistingCourtPhoto = updatedCourt.photos().get(1);
        Photo addedNewCourtPhoto = createdCourt.photos().getFirst();
        assertNotNull(addedExistingCourtPhoto.id());
        assertNotNull(addedNewCourtPhoto.id());
        assertGeneratedPhotoName(addedExistingCourtPhoto.name(), "jpeg");
        assertGeneratedPhotoName(addedNewCourtPhoto.name(), "png");
        assertEquals(existingCourtPhotoMimeType, addedExistingCourtPhoto.mimeType());
        assertEquals(newCourtPhotoMimeType, addedNewCourtPhoto.mimeType());
        assertEquals((long) existingCourtPhotoBytes.length, addedExistingCourtPhoto.sizeBytes());
        assertEquals((long) newCourtPhotoBytes.length, addedNewCourtPhoto.sizeBytes());
        assertEquals(result, assertDoesNotThrow(() -> sportsCenterService.get(sportsCenterId)).orElseThrow());
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM photos WHERE id = ?", Integer.class,
                deletedPhotoId));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pending_image_upload", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pending_image_deletion WHERE image_key = ?",
                Integer.class, deletedImageKey));
        verify(storageService).upload(existingCourtPhotoBytes, addedExistingCourtPhoto.name(), existingCourtPhotoMimeType);
        verify(storageService).upload(newCourtPhotoBytes, addedNewCourtPhoto.name(), newCourtPhotoMimeType);
        verify(storageService).delete(deletedImageKey);
    }

    @Test
    public void shouldKeepSportsCenterPendingWhenPatched() {
        SportsCenterEntity pendingCenter = createSportsCenterWithPhotos("pending-photo1.jpg", "pending-photo2.png");
        UUID sportsCenterId = pendingCenter.getId();
        String updatedName = "Updated Pending Center";
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(updatedName);

        SportsCenter result = assertDoesNotThrow(() -> sportsCenterService.patch(sportsCenterId, request,
                new LinkedMultiValueMap<>(), pendingCenter.getVersion(), userId));

        assertFalse(result.approved());

        SportsCenterEntity updatedCenter = sportsCenterRepository.findById(sportsCenterId).orElseThrow();
        assertEquals(updatedName, updatedCenter.getName());
        assertFalse(updatedCenter.isApproved());
    }

    @Test
    public void shouldDeleteSportsCenterImagesAndTasksWhenStorageDeletionSucceeds() {
        String imageKey1 = "photo1.jpg", imageKey2 = "photo2.png";
        SportsCenterEntity sportsCenterEntity = createSportsCenterWithPhotos(imageKey1, imageKey2);
        UUID sportsCenterId = sportsCenterEntity.getId();
        Long version = sportsCenterEntity.getVersion();
        Integer expectedSportsCenterCount = 0;
        List<String> expectedPendingImageKeys = List.of();

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version, userId));

        Integer sportsCenterCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sports_center
                WHERE id = ?
                """, Integer.class, sportsCenterId);
        List<String> pendingImageKeys = jdbcTemplate.queryForList("""
                SELECT image_key
                FROM pending_image_deletion
                WHERE image_key IN (?, ?)
                """, String.class, imageKey1, imageKey2);
        assertEquals(expectedSportsCenterCount, sportsCenterCount);
        assertEquals(expectedPendingImageKeys, pendingImageKeys);
        verify(storageService).delete(imageKey1);
        verify(storageService).delete(imageKey2);
    }

    @Test
    public void shouldKeepFailedImageDeletionTaskWhenStorageDeletionFails() {
        String failedImageKey = "failed-photo.jpg", deletedImageKey = "photo.png";
        SportsCenterEntity sportsCenterEntity = createSportsCenterWithPhotos(failedImageKey, deletedImageKey);
        UUID sportsCenterId = sportsCenterEntity.getId();
        Long version = sportsCenterEntity.getVersion();
        Integer expectedSportsCenterCount = 0;
        List<String> expectedPendingImageKeys = List.of(failedImageKey);
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        doThrow(deletionException).when(storageService).delete(failedImageKey);

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version, userId));

        Integer sportsCenterCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sports_center
                WHERE id = ?
                """, Integer.class, sportsCenterId);
        List<String> pendingImageKeys = jdbcTemplate.queryForList("""
                SELECT image_key
                FROM pending_image_deletion
                WHERE image_key IN (?, ?)
                """, String.class, failedImageKey, deletedImageKey);
        assertEquals(expectedSportsCenterCount, sportsCenterCount);
        assertEquals(expectedPendingImageKeys, pendingImageKeys);
        verify(storageService).delete(failedImageKey);
        verify(storageService).delete(deletedImageKey);
    }

    private SportsCenterEntity createSportsCenter() {
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        return sportsCenterRepository.save(sportsCenter);
    }

    private Long createAppUser(String username) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO app_users (username, password_hash) VALUES (?, 'encoded-password') RETURNING id
                """, Long.class, username);
    }

    private SportsCenterEntity createSportsCenterWithPhotos(String imageKey1, String imageKey2) {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity("Center", "Moscow", "Lenina 1", "+79001234567");
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            DayType dayType = dayOfWeek == DayOfWeek.MONDAY ? DayType.WORK_DAY : DayType.DAY_OFF;
            DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(sportsCenterEntity, dayOfWeek, dayType);
            if (dayType == DayType.WORK_DAY) {
                TimeRangeEntity timeRangeEntity = new TimeRangeEntity(
                        dayScheduleEntity, LocalTime.of(9, 0), LocalTime.of(18, 0));
                dayScheduleEntity.addTimeRange(timeRangeEntity);
            }
            sportsCenterEntity.addDaySchedule(dayScheduleEntity);
        }
        CourtEntity courtEntity = new CourtEntity(sportsCenterEntity, "Court", (short) 1,
                CourtType.INDOOR, CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true,
                (short) 305, CourtMarking.BASKETBALL_ONLY);
        PhotoEntity photoEntity1 = new PhotoEntity(courtEntity, imageKey1, "image/jpeg", 1_024L, (short) 1);
        PhotoEntity photoEntity2 = new PhotoEntity(courtEntity, imageKey2, "image/png", 2_048L, (short) 2);
        courtEntity.addPhoto(photoEntity1);
        courtEntity.addPhoto(photoEntity2);
        sportsCenterEntity.addCourt(courtEntity);
        return sportsCenterRepository.save(sportsCenterEntity);
    }

    private CreateSportsCenterFixture createValidFixture() throws IOException {
        LocalTime startTime1 = LocalTime.of(9, 0), endTime1 = LocalTime.of(12, 0);
        LocalTime startTime2 = LocalTime.of(13, 0), endTime2 = LocalTime.of(18, 0);
        CreateTimeRangeRequest timeRangeRequest1 = new CreateTimeRangeRequest(startTime1, endTime1);
        CreateTimeRangeRequest timeRangeRequest2 = new CreateTimeRangeRequest(startTime2, endTime2);
        List<CreateDayScheduleRequest> weekScheduleRequests = List.of(
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.WORK_DAY,
                        List.of(timeRangeRequest1, timeRangeRequest2)),
                new CreateDayScheduleRequest(DayOfWeek.TUESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.WEDNESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.THURSDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.FRIDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SATURDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SUNDAY, DayType.OPEN_24_HOURS, List.of()));

        UUID tempId1 = UUID.randomUUID(), tempId2 = UUID.randomUUID();
        Short photoPosition1 = 1, photoPosition2 = 2;
        CreatePhotoRequest photoRequest1 = new CreatePhotoRequest(tempId1, photoPosition1);
        CreatePhotoRequest photoRequest2 = new CreatePhotoRequest(tempId2, photoPosition2);
        Resource photoResource1 = new ClassPathResource("images/image_bytes_validator_test.jpg");
        Resource photoResource2 = new ClassPathResource("images/image_bytes_validator_test.png");
        byte[] photoBytes1 = photoResource1.getContentAsByteArray();
        byte[] photoBytes2 = photoResource2.getContentAsByteArray();
        String mimeType1 = "image/jpeg", mimeType2 = "image/png";
        MockMultipartFile photoFile1 = new MockMultipartFile(tempId1.toString(), "photo1.jpg", mimeType1, photoBytes1);
        MockMultipartFile photoFile2 = new MockMultipartFile(tempId2.toString(), "photo2.png", mimeType2, photoBytes2);
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        files.add(tempId1.toString(), photoFile1);
        files.add(tempId2.toString(), photoFile2);

        String courtName1 = "Court 1", courtName2 = "Court 2";
        Short courtPosition1 = 1, courtPosition2 = 2, courtHeight1 = 305, courtHeight2 = 295;
        CourtType courtType1 = CourtType.INDOOR;
        CourtConfiguration courtConfiguration1 = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial1 = CourtMaterial.WOOD;
        Boolean courtLighting1 = true;
        CourtMarking courtMarking1 = CourtMarking.BASKETBALL_ONLY;
        CreateCourtRequest courtRequest1 = new CreateCourtRequest(
                courtName1, courtPosition1, courtType1, courtConfiguration1, courtMaterial1,
                courtLighting1, courtHeight1, courtMarking1, List.of(photoRequest1, photoRequest2));
        CreateCourtRequest courtRequest2 = new CreateCourtRequest(
                courtName2, courtPosition2, null, null, null, null, courtHeight2, null, List.of());
        List<CreateCourtRequest> courtRequests = List.of(courtRequest1, courtRequest2);

        String sportsCenterName = "Center", sportsCenterCity = "Moscow";
        String sportsCenterAddress = "Lenina 1", sportsCenterPhone = "+79001234589";
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                sportsCenterName, sportsCenterCity, sportsCenterAddress, weekScheduleRequests,
                sportsCenterPhone, courtRequests);

        Map<DayOfWeek, ExpectedDaySchedule> expectedWeekSchedule = Map.of(
                DayOfWeek.MONDAY, new ExpectedDaySchedule(
                        DayScheduleWorkDay.class,
                        List.of(
                                new ExpectedTimeRange(startTime1, endTime1),
                                new ExpectedTimeRange(startTime2, endTime2))),
                DayOfWeek.TUESDAY, new ExpectedDaySchedule(DayScheduleDayOff.class, List.of()),
                DayOfWeek.WEDNESDAY, new ExpectedDaySchedule(DayScheduleDayOff.class, List.of()),
                DayOfWeek.THURSDAY, new ExpectedDaySchedule(DayScheduleOpen24Hours.class, List.of()),
                DayOfWeek.FRIDAY, new ExpectedDaySchedule(DayScheduleOpen24Hours.class, List.of()),
                DayOfWeek.SATURDAY, new ExpectedDaySchedule(DayScheduleDayOff.class, List.of()),
                DayOfWeek.SUNDAY, new ExpectedDaySchedule(DayScheduleOpen24Hours.class, List.of()));
        List<ExpectedCourt> expectedCourts = List.of(
                new ExpectedCourt(courtName1, List.of("jpeg", "png")),
                new ExpectedCourt(courtName2, List.of()));

        return new CreateSportsCenterFixture(sportsCenterRequest, files, expectedWeekSchedule, expectedCourts);
    }

    private void assertGeneratedPhotoName(String name, String extension) {
        assertNotNull(name);
        int separatorIndex = name.lastIndexOf('.');
        assertTrue(separatorIndex > 0);
        assertEquals(extension, name.substring(separatorIndex + 1));
        String uuidPart = name.substring(0, separatorIndex);
        UUID parsedUuid = assertDoesNotThrow(() -> UUID.fromString(uuidPart));
        assertEquals(uuidPart, parsedUuid.toString());
    }
}
