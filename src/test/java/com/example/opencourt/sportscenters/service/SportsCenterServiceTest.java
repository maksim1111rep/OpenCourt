package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PendingImageUploadRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.upload.PhotoUpload;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import com.example.opencourt.sportscenters.validation.CreateSportsCenterUploadValidator;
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
import java.util.HashSet;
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
    private CreateSportsCenterUploadValidator uploadValidator;

    @Mock
    private UniqueDayOfWeekValidator uniqueDayOfWeekValidator;

    @Mock
    private ImageService imageService;

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private PendingImageUploadRepository pendingImageUploadRepository;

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
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        SportsCenter savedSportsCenter = mock(SportsCenter.class);
        ArgumentCaptor<Map<CreatePhotoRequest, PreparedPhotoMetadata>> metadataCaptor =
                ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);
        ArgumentCaptor<PendingImageUploadEntity> pendingImageUploadCaptor =
                ArgumentCaptor.forClass(PendingImageUploadEntity.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(sportsCenterMapper.toEntity(same(mappedSportsCenter))).thenReturn(sportsCenterEntity);
        when(sportsCenterMapper.toModel(same(sportsCenterEntity))).thenReturn(savedSportsCenter);

        SportsCenter result = sportsCenterService.create(fixture.request(), fixture.files());

        assertSame(savedSportsCenter, result);
        InOrder inOrder = inOrder(sportsCenterRepository, imageService, pendingImageUploadRepository);
        verify(uploadValidator).checkValidTemporaryIds(same(fixture.request()), same(fixture.files()));
        verify(uniqueDayOfWeekValidator).validate(eq(fixture.request().weekSchedule()));
        verify(sportsCenterMapper).toModel(same(fixture.request()), metadataCaptor.capture());
        inOrder.verify(pendingImageUploadRepository).save(pendingImageUploadCaptor.capture());
        inOrder.verify(imageService).upload(photoUploadCaptor.capture());
        verify(sportsCenterMapper).toEntity(same(mappedSportsCenter));
        inOrder.verify(sportsCenterRepository).save(same(sportsCenterEntity));
        verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
        verify(imageService, never()).delete(anyString());

        PreparedPhotoMetadata preparedMetadata = metadataCaptor.getValue().get(photoRequest);
        assertNotNull(preparedMetadata);
        String capturedPhotoName = preparedMetadata.name();
        assertGeneratedPhotoName(capturedPhotoName, "jpeg");
        assertEquals(mimeType, preparedMetadata.mimeType());
        assertEquals(photoBytes.length, preparedMetadata.sizeBytes());

        PhotoUpload photoUpload = photoUploadCaptor.getValue();
        assertEquals(preparedMetadata.name(), photoUpload.name());
        assertEquals(mimeType, photoUpload.mimeType());
        assertArrayEquals(photoBytes, photoUpload.file());

        PendingImageUploadEntity pendingImageUpload = pendingImageUploadCaptor.getValue();
        assertEquals(capturedPhotoName, pendingImageUpload.getLoadingImageKey());

        inOrder.verify(pendingImageUploadRepository).deleteByLoadingImageKey(eq(capturedPhotoName));
    }

    @Test
    public void shouldCompensateImageUploadWhenImageUploadFails() throws IOException {
        MockMultipartFile photoFile = createPhotoFile(
                "photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        CreateSportsCenterFixture fixture = createFixture(photoFile);
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        RuntimeException originalException = new RuntimeException("Image upload failed");
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        doThrow(originalException).when(imageService).upload(any(PhotoUpload.class));

        RuntimeException exception = assertThrows(
                RuntimeException.class, () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(originalException, exception);
        InOrder inOrder = inOrder(imageService, pendingImageUploadRepository);
        inOrder.verify(pendingImageUploadRepository).save(any(PendingImageUploadEntity.class));
        inOrder.verify(imageService).upload(photoUploadCaptor.capture());
        inOrder.verify(imageService).delete(photoUploadCaptor.getValue().name());
        inOrder.verify(pendingImageUploadRepository).deleteByLoadingImageKey(anyString());
        verify(sportsCenterMapper, never()).toEntity(any(SportsCenter.class));
        verifyNoInteractions(sportsCenterRepository);
    }

    @Test
    public void shouldNotSaveSportsCenterWhenPhotoPreparationFails() throws IOException {
        UUID temporaryPhotoId = UUID.randomUUID();
        MultipartFile photoFile = mock(MultipartFile.class);
        IOException originalException = new IOException("Unable to read photo bytes");
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);

        when(photoFile.getName()).thenReturn(temporaryPhotoId.toString());
        when(photoFile.getContentType()).thenReturn("image/jpeg");
        when(photoFile.getSize()).thenReturn(3L);
        when(photoFile.getBytes()).thenThrow(originalException);

        CreateSportsCenterFixture fixture = createFixture(photoFile);
        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);

        IOException exception = assertThrows(
                IOException.class, () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(originalException, exception);
        verify(photoFile).getBytes();
        verify(sportsCenterMapper, never()).toEntity(any(SportsCenter.class));
        verifyNoInteractions(imageService, sportsCenterRepository, pendingImageUploadRepository);
    }

    @Test
    public void shouldCompensateAllImageUploadsWhenRepositorySaveFails() throws IOException {
        CreateSportsCenterFixture fixture = createFixture(
                createPhotoFile("photo1.jpg", "image/jpeg", new byte[]{1, 2, 3}),
                createPhotoFile("photo2.png", "image/png", new byte[]{4, 5, 6}));
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        RuntimeException originalException = new RuntimeException("Database save failed");
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);
        ArgumentCaptor<String> deletedImageServiceKeyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> deletedPendingImageUploadKeyCaptor = ArgumentCaptor.forClass(String.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(sportsCenterMapper.toEntity(same(mappedSportsCenter))).thenReturn(sportsCenterEntity);
        when(sportsCenterRepository.save(same(sportsCenterEntity))).thenThrow(originalException);

        RuntimeException exception = assertThrows(
                RuntimeException.class, () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(originalException, exception);
        verify(imageService, times(2)).upload(photoUploadCaptor.capture());
        verify(imageService, times(2)).delete(deletedImageServiceKeyCaptor.capture());
        verify(pendingImageUploadRepository, times(2))
                .save(any(PendingImageUploadEntity.class));
        verify(pendingImageUploadRepository, times(2))
                .deleteByLoadingImageKey(deletedPendingImageUploadKeyCaptor.capture());
        Set<String> imageKeys = uploadedImageKeys(photoUploadCaptor.getAllValues());
        assertEquals(imageKeys, new HashSet<>(deletedImageServiceKeyCaptor.getAllValues()));
        assertEquals(imageKeys, new HashSet<>(deletedPendingImageUploadKeyCaptor.getAllValues()));
        verify(sportsCenterRepository).save(same(sportsCenterEntity));
        verify(sportsCenterMapper, never()).toModel(same(sportsCenterEntity));
    }

    @Test
    public void shouldContinueCompensationAndSuppressDeletionExceptionWhenImageDeletionFails() throws IOException {
        CreateSportsCenterFixture fixture = createFixture(
                createPhotoFile("photo1.jpg", "image/jpeg", new byte[]{1, 2, 3}),
                createPhotoFile("photo2.png", "image/png", new byte[]{4, 5, 6}));
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        RuntimeException originalException = new RuntimeException("Database save failed");
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);
        ArgumentCaptor<String> deletedImageServiceKeyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> deletedPendingImageUploadKeyCaptor = ArgumentCaptor.forClass(String.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(sportsCenterMapper.toEntity(same(mappedSportsCenter))).thenReturn(sportsCenterEntity);
        when(sportsCenterRepository.save(same(sportsCenterEntity))).thenThrow(originalException);
        doThrow(deletionException).doNothing().when(imageService).delete(anyString());

        RuntimeException exception = assertThrows(
                RuntimeException.class, () -> sportsCenterService.create(fixture.request(), fixture.files()));

        assertSame(originalException, exception);
        assertEquals(1, exception.getSuppressed().length);
        assertSame(deletionException, exception.getSuppressed()[0]);
        verify(imageService, times(2)).upload(photoUploadCaptor.capture());
        verify(imageService, times(2)).delete(deletedImageServiceKeyCaptor.capture());
        verify(pendingImageUploadRepository, times(2))
                .save(any(PendingImageUploadEntity.class));
        verify(pendingImageUploadRepository).deleteByLoadingImageKey(deletedPendingImageUploadKeyCaptor.capture());
        Set<String> imageKeys = uploadedImageKeys(photoUploadCaptor.getAllValues());
        assertEquals(imageKeys, new HashSet<>(deletedImageServiceKeyCaptor.getAllValues()));
        assertEquals(1, deletedPendingImageUploadKeyCaptor.getAllValues().size());
        String successfullyDeletedImageKey = deletedImageServiceKeyCaptor.getAllValues().get(1);
        assertEquals(successfullyDeletedImageKey, deletedPendingImageUploadKeyCaptor.getAllValues().getFirst());
    }

    @Test
    public void shouldReturnSportsCenterEvenIfPendingImageUploadDeletionFails() {
        CreateSportsCenterFixture fixture = createFixture(
                createPhotoFile("photo1.jpg", "image/jpeg", new byte[]{1, 2, 3}));
        SportsCenter mappedSportsCenter = mock(SportsCenter.class);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        SportsCenter returnedSportsCenter = mock(SportsCenter.class);
        RuntimeException deletionException = new RuntimeException("Image deletion failed");
        ArgumentCaptor<PhotoUpload> photoUploadCaptor = ArgumentCaptor.forClass(PhotoUpload.class);
        ArgumentCaptor<String> deletedImageServiceKeyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> deletedPendingImageUploadKeyCaptor = ArgumentCaptor.forClass(String.class);

        when(sportsCenterMapper.toModel(same(fixture.request()), anyMap())).thenReturn(mappedSportsCenter);
        when(sportsCenterMapper.toEntity(same(mappedSportsCenter))).thenReturn(sportsCenterEntity);
        when(sportsCenterMapper.toModel(same(sportsCenterEntity))).thenReturn(returnedSportsCenter);
        doThrow(deletionException).when(pendingImageUploadRepository).deleteByLoadingImageKey(anyString());

        SportsCenter sportsCenter = assertDoesNotThrow(
                () ->  sportsCenterService.create(fixture.request(), fixture.files()));
        assertSame(returnedSportsCenter, sportsCenter);

        InOrder inOrder = inOrder(sportsCenterMapper, imageService, pendingImageUploadRepository);
        inOrder.verify(pendingImageUploadRepository).save(any(PendingImageUploadEntity.class));
        inOrder.verify(imageService).upload(photoUploadCaptor.capture());
        inOrder.verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
        verify(imageService, never()).delete(anyString());
        inOrder.verify(pendingImageUploadRepository).deleteByLoadingImageKey(deletedPendingImageUploadKeyCaptor.capture());
        Set<String> imageKeys = uploadedImageKeys(photoUploadCaptor.getAllValues());
        assertEquals(0, deletedImageServiceKeyCaptor.getAllValues().size());
        assertEquals(imageKeys, new HashSet<>(deletedPendingImageUploadKeyCaptor.getAllValues()));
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
        return new MockMultipartFile(
                UUID.randomUUID().toString(), originalFilename, mimeType, bytes);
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

    private Set<String> uploadedImageKeys(List<PhotoUpload> photoUploads) {
        Set<String> uploadedImageKeys = new HashSet<>();
        for (PhotoUpload photoUpload : photoUploads) {
            uploadedImageKeys.add(photoUpload.name());
        }
        return uploadedImageKeys;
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
