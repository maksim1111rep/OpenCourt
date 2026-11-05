package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.PhotoUploadRequestValidator;
import com.example.opencourt.sportscenters.validation.UniqueDayOfWeekValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

    @Mock
    private SportsCenterMapper sportsCenterMapper;

    @Mock
    private PhotoUploadRequestValidator uploadValidator;

    @Mock
    private UniqueDayOfWeekValidator uniqueDayOfWeekValidator;

    @Mock
    private PhotoUploadCoordinator photoUploadCoordinator;

    @Mock
    private ImageService imageService;

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @Mock
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    @InjectMocks
    private SportsCenterService sportsCenterService;

    private record CreateSportsCenterFixture(
            CreateSportsCenterRequest request,
            MultiValueMap<String, MultipartFile> files,
            List<CreatePhotoRequest> photoRequests
    ) {
    }

    @Test
    public void shouldReturnSportsCenterWhenIdExists() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        SportsCenter expectedSportsCenter = mock(SportsCenter.class);
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterMapper.toModel(same(sportsCenterEntity))).thenReturn(expectedSportsCenter);

        Optional<SportsCenter> result = sportsCenterService.get(sportsCenterId);

        assertTrue(result.isPresent());
        assertSame(expectedSportsCenter, result.get());
        verify(sportsCenterRepository).findById(sportsCenterId);
        verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
    }

    @Test
    public void shouldReturnEmptyWhenSportsCenterIdDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterRepository.findById(sportsCenterId)).thenReturn(Optional.empty());

        Optional<SportsCenter> result = sportsCenterService.get(sportsCenterId);

        assertTrue(result.isEmpty());
        verify(sportsCenterRepository).findById(sportsCenterId);
        verifyNoInteractions(sportsCenterMapper);
    }

    @Test
    public void shouldCreateSportsCenterWhenValidData() throws IOException {
        byte[] photoBytes = new byte[]{1, 2, 3};
        String mimeType = "image/jpeg";
        MockMultipartFile photoFile = createPhotoFile("photo.jpg", mimeType, photoBytes);
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        CreatePhotoRequest photoRequest = fixture.photoRequests().getFirst();
        List<String> attemptedImageKeys = List.of("uploaded-photo.jpeg");
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        SportsCenter savedSportsCenter = mock(SportsCenter.class);
        ArgumentCaptor<Map<UUID, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<UUID, PreparedPhotoMetadata>> metadataCaptor = ArgumentCaptor.forClass(Map.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(photoUploadCoordinator.upload(anyMap(), anyMap())).thenReturn(attemptedImageKeys);
        when(sportsCenterMapper.toEntity(same(mappedSportsCenter))).thenReturn(sportsCenterEntity);
        when(sportsCenterMapper.toModel(same(sportsCenterEntity))).thenReturn(savedSportsCenter);

        SportsCenter result = assertDoesNotThrow(() -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(savedSportsCenter, result);
        InOrder inOrder = inOrder(sportsCenterMapper, photoUploadCoordinator, sportsCenterRepository);
        verify(uploadValidator).validate(same(fixture.request()), same(fixture.files()));
        verify(uniqueDayOfWeekValidator).validate(same(fixture.request()));
        inOrder.verify(sportsCenterMapper).toModel(same(fixture.request()), metadataCaptor.capture());
        inOrder.verify(photoUploadCoordinator).upload(filesCaptor.capture(), same(metadataCaptor.getValue()));
        inOrder.verify(sportsCenterMapper).toEntity(same(mappedSportsCenter));
        inOrder.verify(sportsCenterRepository).save(same(sportsCenterEntity));
        inOrder.verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
        inOrder.verify(photoUploadCoordinator).complete(attemptedImageKeys);
        verify(photoUploadCoordinator, never()).compensate(anyList(), any(Exception.class));
        verifyNoInteractions(imageService);

        PreparedPhotoMetadata preparedMetadata = metadataCaptor.getValue().get(photoRequest.tempId());
        assertNotNull(preparedMetadata);
        assertGeneratedPhotoName(preparedMetadata.name(), "jpeg");
        assertEquals(mimeType, preparedMetadata.mimeType());
        assertEquals(photoBytes.length, preparedMetadata.sizeBytes());
        assertSame(photoFile, filesCaptor.getValue().get(photoRequest.tempId()));
    }

    @Test
    public void shouldNotSaveSportsCenterWhenPhotoUploadFails() throws IOException {
        MockMultipartFile photoFile = createPhotoFile("photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        RuntimeException originalException = new RuntimeException("Image upload failed");

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(photoUploadCoordinator.upload(anyMap(), anyMap())).thenThrow(originalException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(originalException, exception);
        verify(photoUploadCoordinator).upload(anyMap(), anyMap());
        verify(photoUploadCoordinator, never()).compensate(anyList(), any(Exception.class));
        verify(photoUploadCoordinator, never()).complete(anyList());
        verify(sportsCenterMapper, never()).toEntity(any(SportsCenter.class));
        verifyNoInteractions(sportsCenterRepository);
        verifyNoInteractions(imageService);
    }

    @Test
    public void shouldNotSaveSportsCenterWhenPhotoMimeTypeIsInvalid() {
        MockMultipartFile photoFile = createPhotoFile("photo.pdf", "application/pdf", new byte[]{1, 2, 3});
        CreateSportsCenterFixture fixture = createFixture(photoFile);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertEquals("Invalid stated mime type for file: application/pdf", exception.getMessage());
        verifyNoInteractions(sportsCenterMapper, photoUploadCoordinator, imageService, sportsCenterRepository);
    }

    @Test
    public void shouldCompensateUploadedPhotosWhenRepositorySaveFails() throws IOException {
        CreateSportsCenterFixture fixture = createFixture(
                createPhotoFile("photo1.jpg", "image/jpeg", new byte[]{1, 2, 3}),
                createPhotoFile("photo2.png", "image/png", new byte[]{4, 5, 6}));
        List<String> attemptedImageKeys = List.of("uploaded-photo1.jpeg", "uploaded-photo2.png");
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        RuntimeException originalException = new RuntimeException("Database save failed");
        ArgumentCaptor<Map<UUID, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<UUID, PreparedPhotoMetadata>> metadataCaptor = ArgumentCaptor.forClass(Map.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(photoUploadCoordinator.upload(anyMap(), anyMap())).thenReturn(attemptedImageKeys);
        when(sportsCenterMapper.toEntity(same(mappedSportsCenter))).thenReturn(sportsCenterEntity);
        when(sportsCenterRepository.save(same(sportsCenterEntity))).thenThrow(originalException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(originalException, exception);
        verify(photoUploadCoordinator).upload(filesCaptor.capture(), metadataCaptor.capture());
        verify(photoUploadCoordinator).compensate(attemptedImageKeys, originalException);
        verify(photoUploadCoordinator, never()).complete(anyList());
        verify(sportsCenterRepository).save(same(sportsCenterEntity));
        verify(sportsCenterMapper, never()).toModel(same(sportsCenterEntity));
        verifyNoInteractions(imageService);
        Set<UUID> expectedTempIds = Set.of(
                fixture.photoRequests().get(0).tempId(), fixture.photoRequests().get(1).tempId());
        assertEquals(expectedTempIds, filesCaptor.getValue().keySet());
        assertEquals(expectedTempIds, metadataCaptor.getValue().keySet());
    }

    @Test
    public void shouldDeleteImagesAndTasksWhenSportsCenterDeletionSucceeds() {
        UUID sportsCenterId = UUID.randomUUID();
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";
        Long version = 1L;
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version))
                .thenReturn(List.of(imageKey1, imageKey2));

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version));

        InOrder inOrder = inOrder(sportsCenterDeletionTransaction, imageService, pendingImageDeletionRepository);
        inOrder.verify(sportsCenterDeletionTransaction).delete(sportsCenterId, version);
        inOrder.verify(imageService).delete(imageKey1);
        inOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey1);
        inOrder.verify(imageService).delete(imageKey2);
        inOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey2);
        verifyNoMoreInteractions(sportsCenterDeletionTransaction, imageService, pendingImageDeletionRepository);
    }

    @Test
    public void shouldKeepDeletionTaskWhenImageDeletionFails() {
        UUID sportsCenterId = UUID.randomUUID();
        String imageKey = "photo.jpg";
        Long version = 1L;
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version)).thenReturn(List.of(imageKey));
        doThrow(deletionException).when(imageService).delete(imageKey);

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version));

        verify(imageService).delete(imageKey);
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldSuppressExceptionWhenPendingImageDeletionFails() {
        UUID sportsCenterId = UUID.randomUUID();
        String imageKey = "photo.jpg";
        Long version = 1L;
        RuntimeException deletionException = new RuntimeException("Pending image deletion failed");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version)).thenReturn(List.of(imageKey));
        doThrow(deletionException).when(pendingImageDeletionRepository).deleteByImageKey(imageKey);

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version));

        InOrder inOrder = inOrder(imageService, pendingImageDeletionRepository);
        inOrder.verify(imageService).delete(imageKey);
        inOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey);
    }

    @Test
    public void shouldContinueDeletingImagesWhenImageDeletionFails() {
        UUID sportsCenterId = UUID.randomUUID();
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";
        Long version = 1L;
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version))
                .thenReturn(List.of(imageKey1, imageKey2));
        doThrow(deletionException).when(imageService).delete(imageKey1);

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version));

        InOrder inOrder = inOrder(imageService, pendingImageDeletionRepository);
        inOrder.verify(imageService).delete(imageKey1);
        inOrder.verify(imageService).delete(imageKey2);
        inOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey2);
        verify(pendingImageDeletionRepository, never()).deleteByImageKey(imageKey1);
    }

    @Test
    public void shouldContinueDeletingImagesWhenPendingImageDeletionFails() {
        UUID sportsCenterId = UUID.randomUUID();
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";
        Long version = 1L;
        RuntimeException deletionException = new RuntimeException("Pending image deletion failed");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version))
                .thenReturn(List.of(imageKey1, imageKey2));
        doThrow(deletionException).when(pendingImageDeletionRepository).deleteByImageKey(imageKey1);

        assertDoesNotThrow(() -> sportsCenterService.delete(sportsCenterId, version));

        InOrder inOrder = inOrder(imageService, pendingImageDeletionRepository);
        inOrder.verify(imageService).delete(imageKey1);
        inOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey1);
        inOrder.verify(imageService).delete(imageKey2);
        inOrder.verify(pendingImageDeletionRepository).deleteByImageKey(imageKey2);
    }

    @Test
    public void shouldPropagateExceptionWhenSportsCenterDeletionFails() {
        UUID sportsCenterId = UUID.randomUUID();
        Long version = 1L;
        RuntimeException expectedException = new RuntimeException("Sports center deletion failed");
        when(sportsCenterDeletionTransaction.delete(sportsCenterId, version)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterService.delete(sportsCenterId, version));

        assertSame(expectedException, actualException);
        verifyNoInteractions(imageService, pendingImageDeletionRepository);
    }

    private MockMultipartFile createPhotoFile(String originalFilename, String mimeType, byte[] bytes) {
        return new MockMultipartFile(UUID.randomUUID().toString(), originalFilename, mimeType, bytes);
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
