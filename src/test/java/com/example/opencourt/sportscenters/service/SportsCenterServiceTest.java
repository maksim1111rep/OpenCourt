package com.example.opencourt.sportscenters.service;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.service.CityService;
import com.example.opencourt.cities.service.exception.CityNotFoundException;
import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.admins.query.SportsCenterAdminsReader;
import com.example.opencourt.sportscenters.service.admins.query.access.SportsCenterAdminsReadAccessRule;
import com.example.opencourt.sportscenters.service.admins.removal.access.SportsCenterAdminsRemovalAccessRule;
import com.example.opencourt.sportscenters.service.assignment.SportsCenterAdminAssignmentValidator;
import com.example.opencourt.sportscenters.service.assignment.access.SportsCenterAdminAssignmentAccessRule;
import com.example.opencourt.sportscenters.service.exception.CenterOwnerAdminAssignmentException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.sportscenters.service.creation.SportsCenterCreationTransaction;
import com.example.opencourt.sportscenters.service.deletion.SportsCenterDeletionTransaction;
import com.example.opencourt.sportscenters.service.patch.access.SportsCenterPatchAccessPrecheck;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplyResult;
import com.example.opencourt.sportscenters.service.patch.plan.SportsCenterPlanner;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.PhotoUploadRequestValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import com.example.opencourt.sportscenters.validation.UniquePatchRequestIdentifiersValidator;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.locking.AppUserLocker;
import com.example.opencourt.user.model.LockedPair;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SportsCenterServiceTest {

    private static final Long USER_ID = 5L;

    @Mock
    private SportsCenterMapper sportsCenterMapper;

    @Mock
    private PhotoUploadRequestValidator uploadValidator;

    @Mock
    private CityService cityService;

    @Mock
    private UniqueDayOfWeekValidator uniqueDayOfWeekValidator;

    @Mock
    private UniquePatchRequestIdentifiersValidator uniquePatchRequestIdentifiersValidator;

    @Mock
    private SportsCenterPlanner sportsCenterPlanner;

    @Mock
    private PhotoCoordinator photoCoordinator;

    @Mock
    private SportsCenterApplier sportsCenterApplier;

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @Mock
    private SportsCenterCreationTransaction sportsCenterCreationTransaction;

    @Mock
    private SportsCenterPatchAccessPrecheck sportsCenterPatchAccessPrecheck;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private SportsCenterAdminAssignmentAccessRule firstAssignmentRule;

    @Mock
    private SportsCenterAdminAssignmentAccessRule secondAssignmentRule;

    @Mock
    private SportsCenterAdminAssignmentValidator assignmentValidator;

    @Mock
    private SportsCenterAdminsReader sportsCenterAdminsReader;

    @Mock
    private SportsCenterAdminsReadAccessRule firstAdminsReadAccessRule;

    @Mock
    private SportsCenterAdminsReadAccessRule secondAdminsReadAccessRule;

    @Mock
    private AppUserLocker appUserLocker;

    @Mock
    private SportsCenterAdminsRemovalAccessRule firstAdminsRemovalAccessRule;

    @Mock
    private SportsCenterAdminsRemovalAccessRule secondAdminsRemovalAccessRule;

    private SportsCenterService sportsCenterService;

    @BeforeEach
    void setUp() {
        sportsCenterService = new SportsCenterService(sportsCenterMapper, uploadValidator, cityService,
                uniqueDayOfWeekValidator, uniquePatchRequestIdentifiersValidator, sportsCenterPlanner,
                sportsCenterApplier, photoCoordinator,
                sportsCenterRepository, sportsCenterDeletionTransaction, sportsCenterCreationTransaction,
                sportsCenterPatchAccessPrecheck, appUserRepository,
                List.of(firstAssignmentRule, secondAssignmentRule), assignmentValidator,
                sportsCenterAdminsReader, List.of(firstAdminsReadAccessRule, secondAdminsReadAccessRule),
                appUserLocker, List.of(firstAdminsRemovalAccessRule, secondAdminsRemovalAccessRule));
    }

    private record AdminAssignmentFixture(
            UUID sportsCenterId,
            AppUserEntity requestingUser,
            AppUserEntity assignedUser,
            SportsCenterEntity sportsCenter
    ) {
    }

    private record AdminRemovalFixture(
            UUID sportsCenterId,
            AppUserEntity requestingUser,
            AppUserEntity targetUser,
            SportsCenterEntity sportsCenter
    ) {

    }

    private record CreateSportsCenterFixture(
            CreateSportsCenterRequest request,
            MultiValueMap<String, MultipartFile> files,
            List<CreatePhotoRequest> photoRequests
    ) {
    }

    @Test
    public void shouldReturnSportsCenterWhenApprovedCenterIsFound() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        sportsCenterEntity.approve();
        SportsCenter expectedSportsCenter = mock(SportsCenter.class);
        when(sportsCenterRepository.findByIdAndApprovedTrueForShare(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterMapper.toModel(same(sportsCenterEntity))).thenReturn(expectedSportsCenter);

        Optional<SportsCenter> result = sportsCenterService.get(sportsCenterId);

        assertTrue(result.isPresent());
        assertSame(expectedSportsCenter, result.get());
        verify(sportsCenterRepository).findByIdAndApprovedTrueForShare(sportsCenterId);
        verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
    }

    @Test
    public void shouldReturnEmptyWhenNoApprovedCenterIsFound() {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterRepository.findByIdAndApprovedTrueForShare(sportsCenterId)).thenReturn(Optional.empty());

        Optional<SportsCenter> result = sportsCenterService.get(sportsCenterId);

        assertTrue(result.isEmpty());
        verify(sportsCenterRepository).findByIdAndApprovedTrueForShare(sportsCenterId);
        verifyNoInteractions(sportsCenterMapper);
    }

    @Test
    public void shouldCreateSportsCenterWhenValidData() throws IOException {
        Long ownerId = 5L;
        byte[] photoBytes = new byte[]{1, 2, 3};
        String mimeType = "image/jpeg";
        MockMultipartFile photoFile = createPhotoFile("photo.jpg", mimeType, photoBytes);
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        CreatePhotoRequest photoRequest = fixture.photoRequests().getFirst();
        List<String> attemptedImageKeys = List.of("uploaded-photo.jpeg");
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenter savedSportsCenter = mock(SportsCenter.class);
        ArgumentCaptor<Map<UUID, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<UUID, PreparedPhotoMetadata>> metadataCaptor = ArgumentCaptor.forClass(Map.class);

        City city = moscow();
        when(cityService.get(moscowId())).thenReturn(city);
        when(sportsCenterMapper.toModel(same(fixture.request()), same(city), anyMap(), eq(ownerId)))
                .thenReturn(mappedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenReturn(attemptedImageKeys);
        when(sportsCenterCreationTransaction.create(mappedSportsCenter)).thenReturn(savedSportsCenter);

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertSame(savedSportsCenter, result);
        InOrder inOrder = inOrder(uploadValidator, uniqueDayOfWeekValidator, cityService, sportsCenterMapper,
                photoCoordinator, sportsCenterCreationTransaction);
        inOrder.verify(uploadValidator).validate(same(fixture.request()), same(fixture.files()));
        inOrder.verify(uniqueDayOfWeekValidator).validate(same(fixture.request()));
        inOrder.verify(cityService).get(moscowId());
        inOrder.verify(sportsCenterMapper).toModel(same(fixture.request()), same(city), metadataCaptor.capture(),
                eq(ownerId));
        inOrder.verify(photoCoordinator).upload(filesCaptor.capture(), same(metadataCaptor.getValue()));
        inOrder.verify(sportsCenterCreationTransaction).create(mappedSportsCenter);
        inOrder.verify(photoCoordinator).complete(attemptedImageKeys);
        verify(photoCoordinator, never()).compensate(anyList(), any(Exception.class));

        PreparedPhotoMetadata preparedMetadata = metadataCaptor.getValue().get(photoRequest.tempId());
        assertNotNull(preparedMetadata);
        assertGeneratedPhotoName(preparedMetadata.name(), "jpeg");
        assertEquals(mimeType, preparedMetadata.mimeType());
        assertEquals(photoBytes.length, preparedMetadata.sizeBytes());
        assertSame(photoFile, filesCaptor.getValue().get(photoRequest.tempId()));
    }

    @Test
    public void shouldStopCreationWhenCityIsNotFound() {
        Long ownerId = 5L;
        MockMultipartFile photoFile = spy(createPhotoFile("photo.jpg", "image/jpeg", new byte[]{1, 2, 3}));
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        CityNotFoundException originalException = new CityNotFoundException(moscowId());
        when(cityService.get(moscowId())).thenThrow(originalException);

        CityNotFoundException exception = assertThrows(CityNotFoundException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertSame(originalException, exception);
        verify(cityService).get(moscowId());
        verify(photoFile, never()).getContentType();
        verify(photoFile, never()).getSize();
        verifyNoInteractions(sportsCenterMapper, photoCoordinator, sportsCenterCreationTransaction);
    }

    @Test
    public void shouldNotSaveSportsCenterWhenPhotoUploadFails() throws IOException {
        Long ownerId = 5L;
        MockMultipartFile photoFile = createPhotoFile("photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        RuntimeException originalException = new RuntimeException("Image upload failed");

        City city = moscow();
        when(cityService.get(moscowId())).thenReturn(city);
        when(sportsCenterMapper.toModel(same(fixture.request()), same(city), anyMap(), eq(ownerId)))
                .thenReturn(mappedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenThrow(originalException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertSame(originalException, exception);
        verify(photoCoordinator).upload(anyMap(), anyMap());
        verify(photoCoordinator, never()).compensate(anyList(), any(Exception.class));
        verify(photoCoordinator, never()).complete(anyList());
        verifyNoInteractions(sportsCenterCreationTransaction);
    }

    @Test
    public void shouldNotSaveSportsCenterWhenPhotoMimeTypeIsInvalid() {
        Long ownerId = 5L;
        MockMultipartFile photoFile = createPhotoFile("photo.pdf", "application/pdf", new byte[]{1, 2, 3});
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        when(cityService.get(moscowId())).thenReturn(moscow());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertEquals("Invalid stated mime type for file: application/pdf", exception.getMessage());
        verifyNoInteractions(sportsCenterMapper, photoCoordinator, sportsCenterCreationTransaction);
    }

    @Test
    public void shouldCompensateUploadedPhotosWhenCreationTransactionFails() throws IOException {
        Long ownerId = 5L;
        CreateSportsCenterFixture fixture = createFixture(
                createPhotoFile("photo1.jpg", "image/jpeg", new byte[]{1, 2, 3}),
                createPhotoFile("photo2.png", "image/png", new byte[]{4, 5, 6}));
        List<String> attemptedImageKeys = List.of("uploaded-photo1.jpeg", "uploaded-photo2.png");
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        RuntimeException originalException = new RuntimeException("Database save failed");
        ArgumentCaptor<Map<UUID, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<UUID, PreparedPhotoMetadata>> metadataCaptor = ArgumentCaptor.forClass(Map.class);

        City city = moscow();
        when(cityService.get(moscowId())).thenReturn(city);
        when(sportsCenterMapper.toModel(same(fixture.request()), same(city), anyMap(), eq(ownerId)))
                .thenReturn(mappedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenReturn(attemptedImageKeys);
        when(sportsCenterCreationTransaction.create(mappedSportsCenter)).thenThrow(originalException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertSame(originalException, exception);
        verify(photoCoordinator).upload(filesCaptor.capture(), metadataCaptor.capture());
        verify(photoCoordinator).compensate(attemptedImageKeys, originalException);
        verify(photoCoordinator, never()).complete(anyList());
        verify(sportsCenterCreationTransaction).create(mappedSportsCenter);
        Set<UUID> expectedTempIds = Set.of(
                fixture.photoRequests().get(0).tempId(), fixture.photoRequests().get(1).tempId());
        assertEquals(expectedTempIds, filesCaptor.getValue().keySet());
        assertEquals(expectedTempIds, metadataCaptor.getValue().keySet());
    }

    @Test
    public void shouldReturnAppliedSportsCenterWhenPatchSucceeds() throws IOException {
        UUID sportsCenterId = UUID.randomUUID();
        long expectedVersion = 1L;
        PatchSportsCenterRequest request = patchRequest();
        MockMultipartFile photoFile1 = createPhotoFile("photo1.jpg", "image/jpeg", new byte[]{1, 2, 3});
        MockMultipartFile photoFile2 = createPhotoFile("photo2.png", "image/png", new byte[]{4, 5});
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        UUID tempId1 = UUID.fromString(photoFile1.getName());
        UUID tempId2 = UUID.fromString(photoFile2.getName());
        files.add(tempId1.toString(), photoFile1);
        files.add(tempId2.toString(), photoFile2);
        SportsCenter plannedSportsCenter = mock(SportsCenter.class);
        SportsCenter savedSportsCenter = mock(SportsCenter.class);
        List<String> uploadedImageKeys = List.of("new-photo1.jpeg", "new-photo2.png");
        List<String> deletedImageKeys = List.of("old-photo1.jpg", "old-photo2.png");
        SportsCenterApplyResult applyResult = new SportsCenterApplyResult(savedSportsCenter, deletedImageKeys);
        ArgumentCaptor<Map<UUID, PreparedPhotoMetadata>> metadataCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<UUID, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(Map.class);
        when(sportsCenterPlanner.plan(eq(sportsCenterId), same(request), anyMap(), eq(expectedVersion)))
                .thenReturn(plannedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenReturn(uploadedImageKeys);
        when(sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID)).thenReturn(applyResult);

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterService.patch(sportsCenterId, request, files, expectedVersion, USER_ID));

        assertSame(savedSportsCenter, result);
        verify(uniqueDayOfWeekValidator).validate(same(request));
        verify(uniquePatchRequestIdentifiersValidator).validate(same(request));
        InOrder patchOrder = inOrder(sportsCenterPatchAccessPrecheck, uploadValidator, sportsCenterPlanner,
                photoCoordinator, sportsCenterApplier);
        patchOrder.verify(sportsCenterPatchAccessPrecheck).check(sportsCenterId, USER_ID);
        patchOrder.verify(uploadValidator).validate(same(request), same(files));
        patchOrder.verify(sportsCenterPlanner).plan(eq(sportsCenterId), same(request), metadataCaptor.capture(),
                eq(expectedVersion));
        patchOrder.verify(photoCoordinator).upload(filesCaptor.capture(), same(metadataCaptor.getValue()));
        patchOrder.verify(sportsCenterApplier).apply(sportsCenterId, plannedSportsCenter, USER_ID);
        verify(photoCoordinator).delete(deletedImageKeys);
        verify(photoCoordinator).complete(uploadedImageKeys);
        assertEquals(Set.of(tempId1, tempId2), metadataCaptor.getValue().keySet());
        assertEquals(Map.of(tempId1, photoFile1, tempId2, photoFile2), filesCaptor.getValue());
        PreparedPhotoMetadata metadata1 = metadataCaptor.getValue().get(tempId1);
        PreparedPhotoMetadata metadata2 = metadataCaptor.getValue().get(tempId2);
        assertGeneratedPhotoName(metadata1.name(), "jpeg");
        assertGeneratedPhotoName(metadata2.name(), "png");
        assertEquals("image/jpeg", metadata1.mimeType());
        assertEquals("image/png", metadata2.mimeType());
        assertEquals(3L, metadata1.sizeBytes());
        assertEquals(2L, metadata2.sizeBytes());
        verify(photoCoordinator, never()).compensate(anyList(), any(Exception.class));
    }

    @Test
    public void shouldStopPatchWhenAccessPrecheckFails() {
        UUID sportsCenterId = UUID.randomUUID();
        RuntimeException expectedException = new RuntimeException("Patch access check failed");
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        doThrow(expectedException).when(sportsCenterPatchAccessPrecheck).check(sportsCenterId, USER_ID);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterService.patch(sportsCenterId, request, files, 1L, USER_ID));

        assertSame(expectedException, actualException);
        verify(sportsCenterPatchAccessPrecheck).check(sportsCenterId, USER_ID);
        verifyNoInteractions(uploadValidator, uniqueDayOfWeekValidator, uniquePatchRequestIdentifiersValidator,
                sportsCenterPlanner, photoCoordinator, sportsCenterApplier);
    }

    @Test
    public void shouldStopPatchWhenPhotoUploadValidationFails() {
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        IllegalArgumentException expectedException = new IllegalArgumentException("Invalid photos");
        doThrow(expectedException).when(uploadValidator).validate(request, files);

        IllegalArgumentException actualException = assertThrows(IllegalArgumentException.class,
                () -> sportsCenterService.patch(UUID.randomUUID(), request, files, 1L, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(uniqueDayOfWeekValidator, uniquePatchRequestIdentifiersValidator,
                sportsCenterPlanner, photoCoordinator, sportsCenterApplier);
    }

    @Test
    public void shouldStopPatchWhenDayOfWeekValidationFails() {
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        IllegalArgumentException expectedException = new IllegalArgumentException("Duplicate day");
        doThrow(expectedException).when(uniqueDayOfWeekValidator).validate(request);

        IllegalArgumentException actualException = assertThrows(IllegalArgumentException.class,
                () -> sportsCenterService.patch(UUID.randomUUID(), request, files, 1L, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(uniquePatchRequestIdentifiersValidator, sportsCenterPlanner,
                photoCoordinator, sportsCenterApplier);
    }

    @Test
    public void shouldStopPatchWhenIdentifierValidationFails() {
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        IllegalArgumentException expectedException = new IllegalArgumentException("Duplicate ID");
        doThrow(expectedException).when(uniquePatchRequestIdentifiersValidator).validate(request);

        IllegalArgumentException actualException = assertThrows(IllegalArgumentException.class,
                () -> sportsCenterService.patch(UUID.randomUUID(), request, files, 1L, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(sportsCenterPlanner, photoCoordinator, sportsCenterApplier);
    }

    @Test
    public void shouldNotUploadPhotosWhenPatchPlanningFails() {
        UUID sportsCenterId = UUID.randomUUID();
        long expectedVersion = 1L;
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        SportsCenterVersionConflictException expectedException = new SportsCenterVersionConflictException();
        when(sportsCenterPlanner.plan(eq(sportsCenterId), same(request), anyMap(), eq(expectedVersion)))
                .thenThrow(expectedException);

        SportsCenterVersionConflictException actualException = assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterService.patch(sportsCenterId, request, files, expectedVersion, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(photoCoordinator, sportsCenterApplier);
    }

    @Test
    public void shouldNotApplyPatchWhenPhotoUploadFails() throws IOException {
        UUID sportsCenterId = UUID.randomUUID();
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        SportsCenter plannedSportsCenter = mock(SportsCenter.class);
        IOException expectedException = new IOException("Upload failed");
        when(sportsCenterPlanner.plan(eq(sportsCenterId), same(request), anyMap(), eq(1L)))
                .thenReturn(plannedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenThrow(expectedException);

        IOException actualException = assertThrows(IOException.class,
                () -> sportsCenterService.patch(sportsCenterId, request, files, 1L, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(sportsCenterApplier);
        verify(photoCoordinator, never()).compensate(anyList(), any(Exception.class));
        verify(photoCoordinator, never()).complete(anyList());
        verify(photoCoordinator, never()).delete(anyList());
    }

    @Test
    public void shouldCompensateUploadedPhotosWhenPatchApplyFails() throws IOException {
        UUID sportsCenterId = UUID.randomUUID();
        PatchSportsCenterRequest request = patchRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        SportsCenter plannedSportsCenter = mock(SportsCenter.class);
        List<String> uploadedImageKeys = List.of("new-photo1.jpg", "new-photo2.png");
        SportsCenterVersionConflictException expectedException = new SportsCenterVersionConflictException();
        when(sportsCenterPlanner.plan(eq(sportsCenterId), same(request), anyMap(), eq(1L)))
                .thenReturn(plannedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenReturn(uploadedImageKeys);
        when(sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID)).thenThrow(expectedException);

        SportsCenterVersionConflictException actualException = assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterService.patch(sportsCenterId, request, files, 1L, USER_ID));

        assertSame(expectedException, actualException);
        verify(photoCoordinator).compensate(uploadedImageKeys, expectedException);
        verify(photoCoordinator, never()).delete(anyList());
        verify(photoCoordinator, never()).complete(anyList());
    }

    @Test
    public void shouldNotPlanPatchWhenPhotoMimeTypeIsInvalid() {
        PatchSportsCenterRequest request = patchRequest();
        MockMultipartFile photoFile = createPhotoFile("photo.pdf", "application/pdf", new byte[]{1, 2, 3});
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        files.add(photoFile.getName(), photoFile);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> sportsCenterService.patch(UUID.randomUUID(), request, files, 1L, USER_ID));

        assertEquals("Invalid stated mime type for file: application/pdf", exception.getMessage());
        verifyNoInteractions(sportsCenterPlanner, photoCoordinator, sportsCenterApplier);
    }

    @Test
    public void shouldDeleteSportsCenterAndDelegatePhotoDeletion() {
        UUID sportsCenterId = UUID.randomUUID();
        Long version = 1L;
        List<String> imageKeys = List.of("photo1.jpg", "photo2.png");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version, USER_ID)).thenReturn(imageKeys);

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version, USER_ID));

        InOrder deletionOrder = inOrder(sportsCenterDeletionTransaction, photoCoordinator);
        deletionOrder.verify(sportsCenterDeletionTransaction).delete(sportsCenterId, version, USER_ID);
        deletionOrder.verify(photoCoordinator).delete(imageKeys);
        verifyNoMoreInteractions(sportsCenterDeletionTransaction, photoCoordinator);
    }

    @Test
    public void shouldPropagateExceptionWhenSportsCenterDeletionFails() {
        UUID sportsCenterId = UUID.randomUUID();
        Long version = 1L;
        RuntimeException expectedException = new RuntimeException("Sports center deletion failed");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version, USER_ID)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterService.delete(sportsCenterId, version, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(photoCoordinator);
    }

    @Test
    public void shouldRejectAdminsReadingWhenRequestingUserDoesNotExist() {
        AdminsReadFixture fixture = adminsReadFixture();
        Long requestingUserId = 1L;
        when(appUserRepository.findByIdForShare(requestingUserId)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.getAdmins(fixture.sportsCenterId(), 1, 2, requestingUserId));

        verify(appUserRepository).findByIdForShare(requestingUserId);
        verifyNoMoreInteractions(appUserRepository);
        verifyNoInteractions(sportsCenterRepository, firstAdminsReadAccessRule, secondAdminsReadAccessRule,
                sportsCenterAdminsReader);
    }

    @Test
    public void shouldRejectAdminsReadingWhenSportsCenterDoesNotExist() {
        AdminsReadFixture fixture = adminsReadFixture();
        Long requestingUserId = 1L;
        when(appUserRepository.findByIdForShare(requestingUserId)).thenReturn(Optional.of(fixture.requestingUser()));
        when(sportsCenterRepository.findByIdForShare(fixture.sportsCenterId())).thenReturn(Optional.empty());

        assertThrows(SportsCenterNotFoundException.class,
                () -> sportsCenterService.getAdmins(fixture.sportsCenterId(), 1, 2, requestingUserId));

        verify(appUserRepository).findByIdForShare(requestingUserId);
        verify(sportsCenterRepository).findByIdForShare(fixture.sportsCenterId());
        verifyNoMoreInteractions(appUserRepository, sportsCenterRepository);
        verifyNoInteractions(firstAdminsReadAccessRule, secondAdminsReadAccessRule, sportsCenterAdminsReader);
    }

    @Test
    public void shouldRejectAdminsReadingWhenNoAccessRuleAllows() {
        AdminsReadFixture fixture = adminsReadFixture();
        Long requestingUserId = 1L;
        when(appUserRepository.findByIdForShare(requestingUserId)).thenReturn(Optional.of(fixture.requestingUser()));
        when(sportsCenterRepository.findByIdForShare(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
        when(firstAdminsReadAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(false);
        when(secondAdminsReadAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.getAdmins(fixture.sportsCenterId(), 1, 2, requestingUserId));

        verify(appUserRepository).findByIdForShare(requestingUserId);
        verify(sportsCenterRepository).findByIdForShare(fixture.sportsCenterId());
        verify(firstAdminsReadAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verify(secondAdminsReadAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verifyNoMoreInteractions(appUserRepository, sportsCenterRepository,
                firstAdminsReadAccessRule, secondAdminsReadAccessRule);
        verifyNoInteractions(sportsCenterAdminsReader);
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    public void shouldReturnAdminsWhenAnyReadAccessRuleAllows(boolean firstAllows, boolean secondAllows) {
        AdminsReadFixture fixture = adminsReadFixture();
        Long requestingUserId = 1L;
        int pageNumber = 1, pageSize = 2;
        long expectedTotalElements = 5L;
        Long expectedVersion = 3L;
        Set<UserRole> adminRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        List<AppUserResponse> expectedAdmins = List.of(
                new AppUserResponse(2L, "Anya1", adminRoles), new AppUserResponse(3L, "Boris", adminRoles));
        Page<AppUserResponse> page =
                new PageImpl<>(expectedAdmins, PageRequest.of(pageNumber, pageSize), expectedTotalElements);
        SportsCenterAdminsResponse expectedResponse = new SportsCenterAdminsResponse(expectedVersion, page);
        when(appUserRepository.findByIdForShare(requestingUserId)).thenReturn(Optional.of(fixture.requestingUser()));
        when(sportsCenterRepository.findByIdForShare(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
        lenient().when(firstAdminsReadAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(firstAllows);
        lenient().when(secondAdminsReadAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(secondAllows);
        when(sportsCenterAdminsReader.read(pageNumber, pageSize, fixture.sportsCenterId())).thenReturn(page);

        SportsCenterAdminsResponse actualResponse = assertDoesNotThrow(
                () -> sportsCenterService.getAdmins(fixture.sportsCenterId(), pageNumber, pageSize, requestingUserId));

        assertEquals(expectedResponse, actualResponse);
        InOrder readingOrder = inOrder(appUserRepository, sportsCenterRepository, sportsCenterAdminsReader);
        readingOrder.verify(appUserRepository).findByIdForShare(requestingUserId);
        readingOrder.verify(sportsCenterRepository).findByIdForShare(fixture.sportsCenterId());
        readingOrder.verify(sportsCenterAdminsReader).read(pageNumber, pageSize, fixture.sportsCenterId());
        verifyNoMoreInteractions(appUserRepository, sportsCenterRepository, sportsCenterAdminsReader);
    }

    @Test
    public void shouldPropagateExceptionWhenAdminsReaderFails() {
        AdminsReadFixture fixture = adminsReadFixture();
        Long requestingUserId = 1L;
        RuntimeException expectedException = new IllegalStateException("Admins reading failed");
        when(appUserRepository.findByIdForShare(requestingUserId)).thenReturn(Optional.of(fixture.requestingUser()));
        when(sportsCenterRepository.findByIdForShare(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
        when(firstAdminsReadAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(false);
        when(secondAdminsReadAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);
        when(sportsCenterAdminsReader.read(1, 2, fixture.sportsCenterId())).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterService.getAdmins(fixture.sportsCenterId(), 1, 2, requestingUserId));

        assertSame(expectedException, actualException);
        verify(appUserRepository).findByIdForShare(requestingUserId);
        verify(sportsCenterRepository).findByIdForShare(fixture.sportsCenterId());
        verify(firstAdminsReadAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verify(secondAdminsReadAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verify(sportsCenterAdminsReader).read(1, 2, fixture.sportsCenterId());
        verifyNoMoreInteractions(appUserRepository, sportsCenterRepository, sportsCenterAdminsReader,
                firstAdminsReadAccessRule, secondAdminsReadAccessRule);
    }

    private AdminsReadFixture adminsReadFixture() {
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity requestingUser = new AppUserEntity(1L, "owner", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Center", moscowEntity(), "Lenina 1", "+79001234567");
        sportsCenter.setOwnerId(1L);
        ReflectionTestUtils.setField(sportsCenter, "id", sportsCenterId);
        ReflectionTestUtils.setField(sportsCenter, "version", 3L);
        return new AdminsReadFixture(sportsCenterId, requestingUser, sportsCenter);
    }

    private record AdminsReadFixture(
            UUID sportsCenterId,
            AppUserEntity requestingUser,
            SportsCenterEntity sportsCenter
    ) {
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    public void shouldAssignAdminWhenAnyAssignmentAccessRuleAllows(boolean firstAllows, boolean secondAllows) {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<Long> expectedAdminIds = Set.of(assignedUserId, 40L, 50L);
        stubAssignmentLookups(fixture);
        lenient().when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(firstAllows);
        lenient().when(secondAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(secondAllows);

        assertDoesNotThrow(
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verify(assignmentValidator).validate(fixture.assignedUser(), fixture.sportsCenter());
        verifyAssignmentLookups(fixture);
    }

    @Test
    public void shouldAssignAdminWhenAssignedUserAlreadyHasAdminRole() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        fixture.assignedUser().addRole(UserRole.CENTER_ADMIN);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<Long> expectedAdminIds = Set.of(assignedUserId, 40L, 50L);
        stubAssignmentLookups(fixture);
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);

        assertDoesNotThrow(
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verify(assignmentValidator).validate(fixture.assignedUser(), fixture.sportsCenter());
        verifyAssignmentLookups(fixture);
    }

    @Test
    public void shouldKeepRolesAndAssignmentsWhenAdminAssignmentIsRepeated() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        fixture.assignedUser().addRole(UserRole.CENTER_ADMIN);
        fixture.sportsCenter().addAdmin(assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<Long> expectedAdminIds = Set.of(assignedUserId, 40L, 50L);
        stubAssignmentLookups(fixture);
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);

        assertDoesNotThrow(
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verify(assignmentValidator).validate(fixture.assignedUser(), fixture.sportsCenter());
        verifyAssignmentLookups(fixture);
    }

    @Test
    public void shouldAssignUserWhenHeadAdminAssignsThemselves() {
        Long userId = 10L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(userId, userId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_ADMIN);
        Set<Long> expectedAdminIds = Set.of(userId, 40L, 50L);
        stubAssignmentLookups(fixture);
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);

        assertDoesNotThrow(() -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), userId, 3L, userId));

        assertEquals(expectedRoles, fixture.requestingUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verify(assignmentValidator).validate(fixture.requestingUser(), fixture.sportsCenter());
        verifyAssignmentLookups(fixture);
        verifyNoMoreInteractions(appUserRepository);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenRequestingUserDoesNotExist() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER);
        when(appUserLocker.lockPairForNoKeyUpdate(requestingUserId, assignedUserId))
                .thenReturn(new LockedPair(Optional.empty(), Optional.of(fixture.assignedUser)));

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        verify(appUserLocker).lockPairForNoKeyUpdate(requestingUserId, assignedUserId);
        verifyNoInteractions(sportsCenterRepository, firstAssignmentRule, secondAssignmentRule, assignmentValidator);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenSportsCenterDoesNotExist() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER);

        when(appUserLocker.lockPairForNoKeyUpdate(requestingUserId, assignedUserId))
                .thenReturn(new LockedPair(Optional.of(fixture.requestingUser), Optional.of(fixture.assignedUser)));
        when(sportsCenterRepository.findByIdForUpdate(fixture.sportsCenterId())).thenReturn(Optional.empty());

        assertThrows(SportsCenterNotFoundException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        verify(appUserLocker).lockPairForNoKeyUpdate(requestingUserId, assignedUserId);
        verify(sportsCenterRepository).findByIdForUpdate(fixture.sportsCenterId());
        verifyNoInteractions(firstAssignmentRule, secondAssignmentRule, assignmentValidator);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenNoAccessRuleAllows() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER);
        Set<Long> expectedAdminIds = Set.of(40L, 50L);
        stubAssignmentLookups(fixture);

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verifyAssignmentLookups(fixture);
        verify(firstAssignmentRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verify(secondAssignmentRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verifyNoInteractions(assignmentValidator);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenVersionIsMissing() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER);
        Set<Long> expectedAdminIds = Set.of(40L, 50L);
        stubAssignmentLookups(fixture);
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);

        assertThrows(SportsCenterVersionRequiredException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, null, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verifyAssignmentLookups(fixture);
        verifyNoInteractions(assignmentValidator);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenVersionIsStale() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER);
        Set<Long> expectedAdminIds = Set.of(40L, 50L);
        stubAssignmentLookups(fixture);
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);

        assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 2L, requestingUserId));

        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verifyAssignmentLookups(fixture);
        verifyNoInteractions(assignmentValidator);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenAssignedUserDoesNotExist() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        Set<UserRole> expectedRequestingRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN);
        Set<Long> expectedAdminIds = Set.of(40L, 50L);
        when(appUserLocker.lockPairForNoKeyUpdate(requestingUserId, assignedUserId))
                .thenReturn(new LockedPair(Optional.of(fixture.requestingUser), Optional.empty()));
        when(sportsCenterRepository.findByIdForUpdate(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);

        assertThrows(UserNotFoundException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertEquals(expectedRequestingRoles, fixture.requestingUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verifyAssignmentLookups(fixture);
        verifyNoInteractions(assignmentValidator);
    }

    @Test
    public void shouldRejectAdminAssignmentWhenValidatorRejectsOwner() {
        Long requestingUserId = 10L, assignedUserId = 20L;
        AdminAssignmentFixture fixture = adminAssignmentFixture(requestingUserId, assignedUserId);
        fixture.sportsCenter().setOwnerId(assignedUserId);
        fixture.assignedUser().addRole(UserRole.CENTER_CREATOR);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR);
        Set<Long> expectedAdminIds = Set.of(40L, 50L);
        CenterOwnerAdminAssignmentException expectedException = new CenterOwnerAdminAssignmentException();
        stubAssignmentLookups(fixture);
        when(firstAssignmentRule.allows(fixture.requestingUser(), fixture.sportsCenter())).thenReturn(true);
        doThrow(expectedException).when(assignmentValidator).validate(fixture.assignedUser(), fixture.sportsCenter());

        CenterOwnerAdminAssignmentException actualException = assertThrows(CenterOwnerAdminAssignmentException.class,
                () -> sportsCenterService.assignAdmin(fixture.sportsCenterId(), assignedUserId, 3L, requestingUserId));

        assertSame(expectedException, actualException);
        assertEquals(expectedRoles, fixture.assignedUser().getRoles());
        assertEquals(expectedAdminIds, fixture.sportsCenter().getAdminIds());
        verifyAssignmentLookups(fixture);
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    void shouldRemoveAdminWhenAnyAccessRuleAllows(boolean firstAllows, boolean secondAllows) {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(40L, 50L);
        stubRemovalLookups(fixture);

        lenient().when(firstAdminsRemovalAccessRule.allows(fixture.requestingUser, fixture.sportsCenter))
                .thenReturn(firstAllows);
        lenient().when(secondAdminsRemovalAccessRule.allows(fixture.requestingUser, fixture.sportsCenter))
                .thenReturn(secondAllows);
        assertDoesNotThrow(
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId, targetUserId, 3L, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verifyRemovalLookups(fixture);
    }

    @Test
    void shouldRejectAdminRemovalWhenRequestingUserDoesNotExist() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(targetUserId, 40L, 50L);
        when(appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId))
                .thenReturn(new LockedPair(Optional.empty(), Optional.of(fixture.targetUser())));

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), targetUserId, 3L, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verify(appUserLocker).lockPairForNoKeyUpdate(requestingUserId, targetUserId);
        verifyNoInteractions(sportsCenterRepository, firstAdminsRemovalAccessRule, secondAdminsRemovalAccessRule);
    }

    @Test
    void shouldRejectAdminRemovalWhenSportsCenterDoesNotExist() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(targetUserId, 40L, 50L);

        when(appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId))
                .thenReturn(new LockedPair(Optional.of(fixture.requestingUser()), Optional.of(fixture.targetUser())));
        when(sportsCenterRepository.findByIdForNoKeyUpdate(fixture.sportsCenterId())).thenReturn(Optional.empty());

        assertThrows(SportsCenterNotFoundException.class,
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), targetUserId, 3L, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verifyRemovalLookups(fixture);
        verifyNoInteractions(firstAdminsRemovalAccessRule, secondAdminsRemovalAccessRule);
    }

    @Test
    void shouldRejectAdminRemovalWhenVersionIsMissing() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(targetUserId, 40L, 50L);
        stubRemovalLookups(fixture);
        when(firstAdminsRemovalAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(true);

        assertThrows(SportsCenterVersionRequiredException.class,
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), targetUserId, null, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verifyRemovalLookups(fixture);
        verify(firstAdminsRemovalAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
    }

    @Test
    void shouldRejectAdminRemovalWhenVersionIsStale() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(targetUserId, 40L, 50L);
        stubRemovalLookups(fixture);
        when(firstAdminsRemovalAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(true);

        assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), targetUserId, 2L, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verifyRemovalLookups(fixture);
        verify(firstAdminsRemovalAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verifyNoInteractions(secondAdminsRemovalAccessRule);
    }

    @Test
    void shouldRejectAdminRemovalWhenNoAccessRuleAllows() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(targetUserId, 40L, 50L);
        stubRemovalLookups(fixture);

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), targetUserId, 3L, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verifyRemovalLookups(fixture);
        verify(firstAdminsRemovalAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verify(secondAdminsRemovalAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
    }


    @Test
    void shouldRejectAdminRemovalWhenTargetUserDoesNotExist() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AdminRemovalFixture fixture = adminRemovalFixture(requestingUserId, targetUserId);
        Set<Long> expectedAdmins = Set.of(targetUserId, 40L, 50L);
        when(appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId))
                .thenReturn(new LockedPair(Optional.of(fixture.requestingUser()), Optional.empty()));
        when(sportsCenterRepository.findByIdForNoKeyUpdate(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
        when(firstAdminsRemovalAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(true);

        assertThrows(UserNotFoundException.class,
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), targetUserId, 3L, requestingUserId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        verifyRemovalLookups(fixture);
        verify(firstAdminsRemovalAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verifyNoInteractions(secondAdminsRemovalAccessRule);
    }

    @Test
    void shouldRemoveAdminWhenHeadAdminRemovesThemselves() {
        Long userId = 10L;
        AdminRemovalFixture fixture = adminRemovalFixture(userId, userId);
        Set<Long> expectedAdmins = Set.of(40L, 50L);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_ADMIN);
        fixture.requestingUser().addRole(UserRole.CENTER_ADMIN);
        stubRemovalLookups(fixture);
        when(firstAdminsRemovalAccessRule.allows(fixture.requestingUser(), fixture.sportsCenter()))
                .thenReturn(true);

        assertDoesNotThrow(
                () -> sportsCenterService.removeAdmin(fixture.sportsCenterId(), userId, 3L, userId));

        assertEquals(expectedAdmins, fixture.sportsCenter().getAdminIds());
        assertEquals(expectedRoles, fixture.requestingUser().getRoles());
        verifyRemovalLookups(fixture);
        verify(firstAdminsRemovalAccessRule).allows(fixture.requestingUser(), fixture.sportsCenter());
        verifyNoInteractions(secondAdminsRemovalAccessRule);
    }

    private void stubRemovalLookups(AdminRemovalFixture fixture) {
        when(appUserLocker.lockPairForNoKeyUpdate(fixture.requestingUser().getId(), fixture.targetUser.getId()))
                .thenReturn(new LockedPair(Optional.of(fixture.requestingUser), Optional.of(fixture.targetUser)));
        when(sportsCenterRepository.findByIdForNoKeyUpdate(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
    }

    private void verifyRemovalLookups(AdminRemovalFixture fixture) {
        verify(appUserLocker).lockPairForNoKeyUpdate(fixture.requestingUser().getId(), fixture.targetUser.getId());
        verify(sportsCenterRepository).findByIdForNoKeyUpdate(fixture.sportsCenterId());
    }

    private AdminRemovalFixture adminRemovalFixture(Long requestingUserId, Long targetUserId) {
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity requestingUser = new AppUserEntity(requestingUserId, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        AppUserEntity targetUser = requestingUserId.equals(targetUserId) ? requestingUser : new AppUserEntity(
                targetUserId, "user1", "encoded-password", Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        ReflectionTestUtils.setField(sportsCenter, "id", sportsCenterId);
        ReflectionTestUtils.setField(sportsCenter, "version", 3L);
        sportsCenter.setOwnerId(30L);
        sportsCenter.addAdmin(targetUserId);
        sportsCenter.addAdmin(40L);
        sportsCenter.addAdmin(50L);
        return new AdminRemovalFixture(sportsCenterId, requestingUser, targetUser, sportsCenter);
    }

    private void stubAssignmentLookups(AdminAssignmentFixture fixture) {
        when(appUserLocker.lockPairForNoKeyUpdate(fixture.requestingUser().getId(), fixture.assignedUser().getId()))
                .thenReturn(new LockedPair(Optional.of(fixture.requestingUser), Optional.of(fixture.assignedUser)));
        when(sportsCenterRepository.findByIdForUpdate(fixture.sportsCenterId()))
                .thenReturn(Optional.of(fixture.sportsCenter()));
    }

    private void verifyAssignmentLookups(AdminAssignmentFixture fixture) {
        verify(appUserLocker).lockPairForNoKeyUpdate(fixture.requestingUser().getId(), fixture.assignedUser().getId());
        verify(sportsCenterRepository).findByIdForUpdate(fixture.sportsCenterId());
    }

    private AdminAssignmentFixture adminAssignmentFixture(Long requestingUserId, Long assignedUserId) {
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity requestingUser = new AppUserEntity(requestingUserId, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        AppUserEntity assignedUser = requestingUserId.equals(assignedUserId) ? requestingUser
                : new AppUserEntity(assignedUserId, "user", "encoded-password", Set.of(UserRole.USER));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        ReflectionTestUtils.setField(sportsCenter, "id", sportsCenterId);
        ReflectionTestUtils.setField(sportsCenter, "version", 3L);
        sportsCenter.setOwnerId(30L);
        sportsCenter.addAdmin(40L);
        sportsCenter.addAdmin(50L);
        return new AdminAssignmentFixture(sportsCenterId, requestingUser, assignedUser, sportsCenter);
    }

    private MockMultipartFile createPhotoFile(String originalFilename, String mimeType, byte[] bytes) {
        return new MockMultipartFile(UUID.randomUUID().toString(), originalFilename, mimeType, bytes);
    }

    private PatchSportsCenterRequest patchRequest() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName("Updated Center");
        return request;
    }

    private CreateSportsCenterFixture createFixture(MultipartFile... photoFiles) {
        List<CreatePhotoRequest> photoRequests = new java.util.ArrayList<>();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        for (int index = 0; index < photoFiles.length; index++) {
            MultipartFile photoFile = photoFiles[index];
            UUID temporaryPhotoId = UUID.fromString(photoFile.getName());
            photoRequests.add(new CreatePhotoRequest(temporaryPhotoId, (short) (index + 1)));
            files.add(temporaryPhotoId.toString(), photoFile);
        }

        CreateCourtRequest courtRequest = new CreateCourtRequest(
                "Court", (short) 1, null, null, null, null, null, null, photoRequests);
        CreateSportsCenterRequest request = new CreateSportsCenterRequest(
                "Center", moscowId(), "Lenina 1", List.of(), "+79001234567", List.of(courtRequest));
        return new CreateSportsCenterFixture(request, files, List.copyOf(photoRequests));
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
