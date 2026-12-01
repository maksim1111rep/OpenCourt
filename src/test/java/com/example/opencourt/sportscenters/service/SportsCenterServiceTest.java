package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.creation.SportsCenterCreationTransaction;
import com.example.opencourt.sportscenters.service.deletion.SportsCenterDeletionTransaction;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.patch.access.SportsCenterPatchAccessPrecheck;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplier;
import com.example.opencourt.sportscenters.service.patch.apply.SportsCenterApplyResult;
import com.example.opencourt.sportscenters.service.patch.plan.SportsCenterPlanner;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.PhotoUploadRequestValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import com.example.opencourt.sportscenters.validation.UniquePatchRequestIdentifiersValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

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

    @InjectMocks
    private SportsCenterService sportsCenterService;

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
        when(sportsCenterRepository.findByIdAndApprovedTrue(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterMapper.toModel(same(sportsCenterEntity))).thenReturn(expectedSportsCenter);

        Optional<SportsCenter> result = sportsCenterService.get(sportsCenterId);

        assertTrue(result.isPresent());
        assertSame(expectedSportsCenter, result.get());
        verify(sportsCenterRepository).findByIdAndApprovedTrue(sportsCenterId);
        verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
    }

    @Test
    public void shouldReturnEmptyWhenNoApprovedCenterIsFound() {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterRepository.findByIdAndApprovedTrue(sportsCenterId)).thenReturn(Optional.empty());

        Optional<SportsCenter> result = sportsCenterService.get(sportsCenterId);

        assertTrue(result.isEmpty());
        verify(sportsCenterRepository).findByIdAndApprovedTrue(sportsCenterId);
        verifyNoInteractions(sportsCenterMapper);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldReturnOwnerIdRegardlessOfApproval(boolean approved) {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedOwnerId = 5L;
        SportsCenterEntity sportsCenter = new SportsCenterEntity();
        sportsCenter.setOwnerId(expectedOwnerId);
        if (approved) {
            sportsCenter.approve();
        }
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        Long ownerId = assertDoesNotThrow(() -> sportsCenterService.getOwnerId(sportsCenterId));

        assertEquals(expectedOwnerId, ownerId);
        verify(sportsCenterRepository).findById(sportsCenterId);
    }

    @Test
    public void shouldReturnNullOwnerIdWhenSportsCenterHasNoOwner() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenter = new SportsCenterEntity();
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        Long ownerId = assertDoesNotThrow(() -> sportsCenterService.getOwnerId(sportsCenterId));

        assertNull(ownerId);
        verify(sportsCenterRepository).findById(sportsCenterId);
    }

    @Test
    public void shouldThrowNotFoundWhenGettingOwnerOfMissingSportsCenter() {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.empty());

        assertThrows(SportsCenterNotFoundException.class, () -> sportsCenterService.getOwnerId(sportsCenterId));

        verify(sportsCenterRepository).findById(sportsCenterId);
    }

    @ParameterizedTest
    @ValueSource(longs = {5L, 6L})
    public void shouldReturnTrueWhenUserIsAmongSportsCenterAdmins(Long userId) {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenter = mock(SportsCenterEntity.class);
        when(sportsCenter.getAdminIds()).thenReturn(Set.of(5L, 6L));
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        boolean isAdmin = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenterId, userId));

        assertTrue(isAdmin);
        verify(sportsCenterRepository).findById(sportsCenterId);
    }

    @Test
    public void shouldReturnFalseWhenUserIsNotAmongSportsCenterAdmins() {
        UUID sportsCenterId = UUID.randomUUID();
        Long userId = 7L;
        SportsCenterEntity sportsCenter = mock(SportsCenterEntity.class);
        when(sportsCenter.getAdminIds()).thenReturn(Set.of(5L, 6L));
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        boolean isAdmin = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenterId, userId));

        assertFalse(isAdmin);
        verify(sportsCenterRepository).findById(sportsCenterId);
    }

    @Test
    public void shouldReturnFalseWhenSportsCenterHasNoAdmins() {
        UUID sportsCenterId = UUID.randomUUID();
        Long userId = 5L;
        SportsCenterEntity sportsCenter = new SportsCenterEntity();
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        boolean isAdmin = assertDoesNotThrow(() -> sportsCenterService.isAdmin(sportsCenterId, userId));

        assertFalse(isAdmin);
        verify(sportsCenterRepository).findById(sportsCenterId);
    }

    @Test
    public void shouldThrowNotFoundWhenCheckingAdminOfMissingSportsCenter() {
        UUID sportsCenterId = UUID.randomUUID();
        Long userId = 5L;
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.empty());

        assertThrows(SportsCenterNotFoundException.class, () -> sportsCenterService.isAdmin(sportsCenterId, userId));

        verify(sportsCenterRepository).findById(sportsCenterId);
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

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap(), eq(ownerId)))
                .thenReturn(mappedSportsCenter);
        when(photoCoordinator.upload(anyMap(), anyMap())).thenReturn(attemptedImageKeys);
        when(sportsCenterCreationTransaction.create(mappedSportsCenter)).thenReturn(savedSportsCenter);

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterService.create(fixture.request(), fixture.files(), ownerId));

        assertSame(savedSportsCenter, result);
        InOrder inOrder = inOrder(sportsCenterMapper, photoCoordinator, sportsCenterCreationTransaction);
        verify(uploadValidator).validate(same(fixture.request()), same(fixture.files()));
        verify(uniqueDayOfWeekValidator).validate(same(fixture.request()));
        inOrder.verify(sportsCenterMapper).toModel(same(fixture.request()), metadataCaptor.capture(), eq(ownerId));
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
    public void shouldNotSaveSportsCenterWhenPhotoUploadFails() throws IOException {
        Long ownerId = 5L;
        MockMultipartFile photoFile = createPhotoFile("photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        RuntimeException originalException = new RuntimeException("Image upload failed");

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap(), eq(ownerId)))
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

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap(), eq(ownerId)))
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
                "Center", "Moscow", "Lenina 1", List.of(), "+79001234567", List.of(courtRequest));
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
