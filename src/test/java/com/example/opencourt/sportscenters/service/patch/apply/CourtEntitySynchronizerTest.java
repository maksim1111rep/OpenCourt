package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.mapper.PhotoMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CourtEntitySynchronizerTest {

    @Mock
    private PhotoMapper photoMapper;

    @InjectMocks
    private CourtEntitySynchronizer courtEntitySynchronizer;

    @Test
    public void shouldThrowIllegalStateExceptionWhenPlannedCourtIdIsNull() {
        Court currentCourt = court(UUID.randomUUID(), List.of());
        Court plannedCourt = court(null, List.of());
        CourtEntity currentEntity = courtEntity(currentCourt, List.of());
        String expectedMessage = "Planned court ID must match the current court ID";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldThrowIllegalStateExceptionWhenPlannedCourtIdDoesNotMatchEntity() {
        Court currentCourt = court(UUID.randomUUID(), List.of());
        Court plannedCourt = court(UUID.randomUUID(), List.of());
        CourtEntity currentEntity = courtEntity(currentCourt, List.of());
        String expectedMessage = "Planned court ID must match the current court ID";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldKeepCourtAndBothPhotosWhenNothingChanged() {
        UUID courtId = UUID.randomUUID();
        Photo plannedPhoto1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo plannedPhoto2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Court plannedCourt = court(courtId, List.of(plannedPhoto1, plannedPhoto2));
        PhotoEntity photoEntity1 = photoEntity(plannedPhoto1);
        PhotoEntity photoEntity2 = photoEntity(plannedPhoto2);
        CourtEntity currentEntity = courtEntity(plannedCourt, List.of(photoEntity1, photoEntity2));

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(List.of(), imageKeysToDelete);
        assertCourtFields(plannedCourt, currentEntity);
        assertEquals(Set.of(photoEntity1, photoEntity2), new HashSet<>(currentEntity.getPhotos()));
        assertPhotoFields(plannedPhoto1, photoEntity1);
        assertPhotoFields(plannedPhoto2, photoEntity2);
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldThrowIllegalStateExceptionWhenSecondPlannedPhotoDoesNotBelongToCourt() {
        UUID courtId = UUID.randomUUID();
        Photo plannedPhoto1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo plannedPhoto2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Court plannedCourt = court(courtId, List.of(plannedPhoto1, plannedPhoto2));
        PhotoEntity currentPhoto = photoEntity(plannedPhoto1);
        CourtEntity currentEntity = courtEntity(plannedCourt, List.of(currentPhoto));
        String expectedMessage = "Planned photo does not belong to the current court: " + plannedPhoto2.id();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(photoMapper);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("secondPhotoMetadataChanges")
    public void shouldThrowIllegalStateExceptionWhenSecondPhotoMetadataChanged(
            String caseName, String secondPhotoName, String secondPhotoMimeType, Long secondPhotoSizeBytes) {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo currentPhoto2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Photo plannedPhoto2 = new Photo(currentPhoto2.id(), secondPhotoName, secondPhotoMimeType,
                secondPhotoSizeBytes, currentPhoto2.position());
        Court currentCourt = court(courtId, List.of(currentPhoto1, currentPhoto2));
        Court plannedCourt = court(courtId, List.of(currentPhoto1, plannedPhoto2));
        PhotoEntity photoEntity1 = photoEntity(currentPhoto1);
        PhotoEntity photoEntity2 = photoEntity(currentPhoto2);
        CourtEntity currentEntity = courtEntity(currentCourt, List.of(photoEntity1, photoEntity2));
        String expectedMessage = "Existing photo metadata must not change: " + plannedPhoto2.id();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldUpdateAllCourtFieldsWhenPlannedValuesChanged() {
        UUID courtId = UUID.randomUUID();
        Photo photo1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo photo2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Court currentCourt = court(courtId, List.of(photo1, photo2));
        String expectedName = "Updated Court";
        Short expectedPosition = 2;
        CourtType expectedType = CourtType.OUTDOOR;
        CourtConfiguration expectedConfiguration = CourtConfiguration.ONE_HOOP;
        CourtMaterial expectedMaterial = CourtMaterial.RUBBER;
        Boolean expectedLighting = false;
        Short expectedHeight = 300;
        CourtMarking expectedMarking = CourtMarking.MULTI_SPORT;
        Court plannedCourt = new Court(courtId, expectedName, expectedPosition, expectedType, expectedConfiguration,
                expectedMaterial, expectedLighting, expectedHeight, expectedMarking, List.of(photo1, photo2));
        PhotoEntity photoEntity1 = photoEntity(photo1);
        PhotoEntity photoEntity2 = photoEntity(photo2);
        CourtEntity currentEntity = courtEntity(currentCourt, List.of(photoEntity1, photoEntity2));

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(List.of(), imageKeysToDelete);
        assertCourtFields(plannedCourt, currentEntity);
        assertEquals(Set.of(photoEntity1, photoEntity2), new HashSet<>(currentEntity.getPhotos()));
        assertPhotoFields(photo1, photoEntity1);
        assertPhotoFields(photo2, photoEntity2);
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldClearNullableCourtFieldsWhenPlannedValuesAreNull() {
        UUID courtId = UUID.randomUUID();
        Photo photo1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo photo2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Court currentCourt = court(courtId, List.of(photo1, photo2));
        Court plannedCourt = new Court(courtId, currentCourt.name(), currentCourt.position(), null, null, null,
                null, null, null, List.of(photo1, photo2));
        PhotoEntity photoEntity1 = photoEntity(photo1);
        PhotoEntity photoEntity2 = photoEntity(photo2);
        CourtEntity currentEntity = courtEntity(currentCourt, List.of(photoEntity1, photoEntity2));

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(List.of(), imageKeysToDelete);
        assertCourtFields(plannedCourt, currentEntity);
        assertEquals(Set.of(photoEntity1, photoEntity2), new HashSet<>(currentEntity.getPhotos()));
        assertPhotoFields(photo1, photoEntity1);
        assertPhotoFields(photo2, photoEntity2);
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldAddBothNewPhotosWhenCourtHadNoPhotos() {
        UUID courtId = UUID.randomUUID();
        Photo plannedPhoto1 = new Photo(null, "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo plannedPhoto2 = new Photo(null, "photo2.png", "image/png", 200L, (short) 2);
        Court currentCourt = court(courtId, List.of());
        Court plannedCourt = court(courtId, List.of(plannedPhoto1, plannedPhoto2));
        CourtEntity currentEntity = courtEntity(currentCourt, List.of());
        PhotoEntity mappedPhoto1 = photoEntity(plannedPhoto1);
        PhotoEntity mappedPhoto2 = photoEntity(plannedPhoto2);
        when(photoMapper.toEntity(same(plannedPhoto1), same(currentEntity))).thenReturn(mappedPhoto1);
        when(photoMapper.toEntity(same(plannedPhoto2), same(currentEntity))).thenReturn(mappedPhoto2);

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(List.of(), imageKeysToDelete);
        assertEquals(Set.of(mappedPhoto1, mappedPhoto2), new HashSet<>(currentEntity.getPhotos()));
        assertPhotoFields(plannedPhoto1, mappedPhoto1);
        assertPhotoFields(plannedPhoto2, mappedPhoto2);
        assertSame(currentEntity, mappedPhoto1.getCourt());
        assertSame(currentEntity, mappedPhoto2.getCourt());
        verify(photoMapper).toEntity(same(plannedPhoto1), same(currentEntity));
        verify(photoMapper).toEntity(same(plannedPhoto2), same(currentEntity));
        verifyNoMoreInteractions(photoMapper);
    }

    @Test
    public void shouldSwapExistingPhotoPositionsWhenPlannedOrderChanged() {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo currentPhoto2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Short expectedPosition1 = currentPhoto2.position();
        Short expectedPosition2 = currentPhoto1.position();
        Photo plannedPhoto1 = new Photo(currentPhoto1.id(), currentPhoto1.name(), currentPhoto1.mimeType(),
                currentPhoto1.sizeBytes(), expectedPosition1);
        Photo plannedPhoto2 = new Photo(currentPhoto2.id(), currentPhoto2.name(), currentPhoto2.mimeType(),
                currentPhoto2.sizeBytes(), expectedPosition2);
        Court currentCourt = court(courtId, List.of(currentPhoto1, currentPhoto2));
        Court plannedCourt = court(courtId, List.of(plannedPhoto1, plannedPhoto2));
        PhotoEntity photoEntity1 = photoEntity(currentPhoto1);
        PhotoEntity photoEntity2 = photoEntity(currentPhoto2);
        CourtEntity currentEntity = courtEntity(currentCourt, List.of(photoEntity1, photoEntity2));

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(List.of(), imageKeysToDelete);
        assertEquals(Set.of(photoEntity1, photoEntity2), new HashSet<>(currentEntity.getPhotos()));
        assertPhotoFields(plannedPhoto1, photoEntity1);
        assertPhotoFields(plannedPhoto2, photoEntity2);
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldRemoveBothPhotosAndReturnTheirKeysWhenPlannedPhotosAreEmpty() {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo currentPhoto2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Court currentCourt = court(courtId, List.of(currentPhoto1, currentPhoto2));
        Court plannedCourt = court(courtId, List.of());
        PhotoEntity photoEntity1 = photoEntity(currentPhoto1);
        PhotoEntity photoEntity2 = photoEntity(currentPhoto2);
        CourtEntity currentEntity = courtEntity(currentCourt, List.of(photoEntity1, photoEntity2));
        Set<String> expectedImageKeys = Set.of(currentPhoto1.name(), currentPhoto2.name());

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(expectedImageKeys.size(), imageKeysToDelete.size());
        assertEquals(expectedImageKeys, new HashSet<>(imageKeysToDelete));
        assertEquals(List.of(), currentEntity.getPhotos());
        assertNull(photoEntity1.getCourt());
        assertNull(photoEntity2.getCourt());
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldApplyCourtAndPhotoChangesTogether() {
        UUID courtId = UUID.randomUUID();
        Photo currentRetainedPhoto = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo removedPhoto = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2);
        Short expectedRetainedPhotoPosition = removedPhoto.position();
        Short newPhotoPosition = currentRetainedPhoto.position();
        Photo plannedRetainedPhoto = new Photo(currentRetainedPhoto.id(), currentRetainedPhoto.name(),
                currentRetainedPhoto.mimeType(), currentRetainedPhoto.sizeBytes(), expectedRetainedPhotoPosition);
        Photo plannedNewPhoto = new Photo(null, "photo3.jpg", "image/jpeg", 300L, newPhotoPosition);
        Court currentCourt = court(courtId, List.of(currentRetainedPhoto, removedPhoto));
        String expectedCourtName = "Updated Court";
        Short expectedCourtPosition = 2;
        Court plannedCourt = new Court(courtId, expectedCourtName, expectedCourtPosition, currentCourt.type(),
                currentCourt.configuration(), currentCourt.material(), currentCourt.lighting(), currentCourt.height(),
                currentCourt.marking(), List.of(plannedRetainedPhoto, plannedNewPhoto));
        PhotoEntity retainedPhotoEntity = photoEntity(currentRetainedPhoto);
        PhotoEntity removedPhotoEntity = photoEntity(removedPhoto);
        CourtEntity currentEntity = courtEntity(currentCourt, List.of(retainedPhotoEntity, removedPhotoEntity));
        PhotoEntity mappedNewPhoto = photoEntity(plannedNewPhoto);
        when(photoMapper.toEntity(same(plannedNewPhoto), same(currentEntity))).thenReturn(mappedNewPhoto);

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> courtEntitySynchronizer.synchronize(currentEntity, plannedCourt));

        assertEquals(List.of(removedPhoto.name()), imageKeysToDelete);
        assertCourtFields(plannedCourt, currentEntity);
        assertEquals(Set.of(retainedPhotoEntity, mappedNewPhoto), new HashSet<>(currentEntity.getPhotos()));
        assertPhotoFields(plannedRetainedPhoto, retainedPhotoEntity);
        assertPhotoFields(plannedNewPhoto, mappedNewPhoto);
        assertNull(removedPhotoEntity.getCourt());
        assertSame(currentEntity, mappedNewPhoto.getCourt());
        verify(photoMapper).toEntity(same(plannedNewPhoto), same(currentEntity));
        verifyNoMoreInteractions(photoMapper);
    }

    private static Stream<Arguments> secondPhotoMetadataChanges() {
        return Stream.of(
                Arguments.of("name changed", "changed-photo2.png", "image/png", 200L),
                Arguments.of("MIME type changed", "photo2.png", "image/jpeg", 200L),
                Arguments.of("size changed", "photo2.png", "image/png", 201L));
    }

    private static Court court(UUID id, List<Photo> photos) {
        return new Court(id, "Court", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos);
    }

    private static CourtEntity courtEntity(Court source, List<PhotoEntity> photos) {
        CourtEntity courtEntity = new CourtEntity(null, source.name(), source.position(), source.type(),
                source.configuration(), source.material(), source.lighting(), source.height(), source.marking());
        ReflectionTestUtils.setField(courtEntity, "id", source.id());
        photos.forEach(courtEntity::addPhoto);
        return courtEntity;
    }

    private static PhotoEntity photoEntity(Photo source) {
        PhotoEntity photoEntity = new PhotoEntity(null, source.name(), source.mimeType(), source.sizeBytes(),
                source.position());
        ReflectionTestUtils.setField(photoEntity, "id", source.id());
        return photoEntity;
    }

    private static void assertCourtFields(Court expected, CourtEntity actual) {
        assertEquals(expected.id(), actual.getId());
        assertEquals(expected.name(), actual.getName());
        assertEquals(expected.position(), actual.getPosition());
        assertEquals(expected.type(), actual.getCourtType());
        assertEquals(expected.configuration(), actual.getCourtConfiguration());
        assertEquals(expected.material(), actual.getCourtMaterial());
        assertEquals(expected.lighting(), actual.getCourtLighting());
        assertEquals(expected.height(), actual.getCourtHoopHeightCm());
        assertEquals(expected.marking(), actual.getCourtMarking());
    }

    private static void assertPhotoFields(Photo expected, PhotoEntity actual) {
        assertEquals(expected.id(), actual.getId());
        assertEquals(expected.name(), actual.getName());
        assertEquals(expected.mimeType(), actual.getMimeType());
        assertEquals(expected.sizeBytes(), actual.getSizeBytes());
        assertEquals(expected.position(), actual.getPosition());
    }
}
