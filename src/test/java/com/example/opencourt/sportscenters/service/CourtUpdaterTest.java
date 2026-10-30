package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.service.exception.CourtNotFoundException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CourtUpdaterTest {

    @Mock
    private PhotoUpdater photoUpdater;

    @InjectMocks
    private CourtUpdater courtUpdater;

    @Test
    public void shouldThrowCourtNotFoundExceptionWhenCourtDoesNotExist() {
        UUID courtId = UUID.randomUUID();
        UpdateCourtRequest request = updateRequest(courtId);

        CourtNotFoundException exception = assertThrows(CourtNotFoundException.class,
                () -> courtUpdater.update(request, Map.of(), Map.of()));

        assertEquals("Could not find court with id: " + courtId, exception.getMessage());
        verifyNoInteractions(photoUpdater);
    }

    @Test
    public void shouldKeepCurrentCourtValuesWhenNoChangesSpecified() {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto = photo(
                UUID.randomUUID(), "photo.jpg", "image/jpeg", 100L, (short) 1);
        Court currentCourt = court(courtId, List.of(currentPhoto));
        UpdateCourtRequest request = updateRequest(courtId);

        Court result = assertDoesNotThrow(() -> courtUpdater.update(request, Map.of(courtId, currentCourt), Map.of()));

        assertEquals(currentCourt, result);
        verifyNoInteractions(photoUpdater);
    }

    @Test
    public void shouldClearPhotosWhenEmptyPhotoListSpecified() {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto = photo(
                UUID.randomUUID(), "photo.jpg", "image/jpeg", 100L, (short) 1);
        Court currentCourt = court(courtId, List.of(currentPhoto));
        UpdateCourtRequest request = updateRequest(courtId);
        request.setPhotos(List.of());
        Court expectedCourt = court(courtId, List.of());

        Court result = assertDoesNotThrow(() -> courtUpdater.update(request, Map.of(courtId, currentCourt), Map.of()));

        assertEquals(expectedCourt, result);
        verifyNoInteractions(photoUpdater);
    }

    @Test
    public void shouldDelegateEveryPhotoUpdateWithCurrentPhotosAndMetadata() {
        UUID courtId = UUID.randomUUID();
        UUID currentPhotoId = UUID.randomUUID();
        UUID otherCurrentPhotoId = UUID.randomUUID();
        UUID temporaryPhotoId = UUID.randomUUID();
        Photo currentPhoto = photo(
                currentPhotoId, "photo1.jpg", "image/jpeg", 100L, (short) 1);
        Photo otherCurrentPhoto = photo(
                otherCurrentPhotoId, "photo2.png", "image/png", 200L, (short) 2);
        Court currentCourt = court(courtId, List.of(currentPhoto, otherCurrentPhoto));
        Map<UUID, Photo> currentPhotosById = Map.of(currentPhotoId, currentPhoto,
                otherCurrentPhotoId, otherCurrentPhoto);
        PreparedPhotoMetadata metadata =
                new PreparedPhotoMetadata("photo3.jpg", "image/jpeg", 300L);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of(temporaryPhotoId, metadata);

        PatchPhotoRequest existingPhotoRequest = existingPhotoRequest(currentPhotoId, (short) 2);
        PatchPhotoRequest newPhotoRequest = newPhotoRequest(temporaryPhotoId, (short) 1);
        UpdateCourtRequest request = updateRequest(courtId);
        request.setPhotos(List.of(existingPhotoRequest, newPhotoRequest));

        Photo updatedExistingPhoto = photo(
                currentPhotoId, "photo1.jpg", "image/jpeg", 100L, (short) 2);
        Photo newPhoto = photo(null, "photo3.jpg", "image/jpeg", 300L, (short) 1);
        when(photoUpdater.update(same(existingPhotoRequest), eq(currentPhotosById), same(metadataByTempId)))
                .thenReturn(updatedExistingPhoto);
        when(photoUpdater.update(same(newPhotoRequest), eq(currentPhotosById), same(metadataByTempId)))
                .thenReturn(newPhoto);
        Court expectedCourt = court(courtId, List.of(updatedExistingPhoto, newPhoto));

        Court result = assertDoesNotThrow(
                () -> courtUpdater.update(request, Map.of(courtId, currentCourt), metadataByTempId));

        assertEquals(expectedCourt, result);
        verify(photoUpdater).update(same(existingPhotoRequest), eq(currentPhotosById), same(metadataByTempId));
        verify(photoUpdater).update(same(newPhotoRequest), eq(currentPhotosById), same(metadataByTempId));
        verifyNoMoreInteractions(photoUpdater);
    }

    @Test
    public void shouldUpdateAllSpecifiedScalarFields() {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto = photo(
                UUID.randomUUID(), "photo.jpg", "image/jpeg", 100L, (short) 1);
        Court currentCourt = court(courtId, List.of(currentPhoto));
        UpdateCourtRequest request = updateRequest(courtId);
        request.setName("Updated Court");
        request.setPosition((short) 2);
        request.setType(CourtType.OUTDOOR);
        request.setConfiguration(CourtConfiguration.ONE_HOOP);
        request.setMaterial(CourtMaterial.RUBBER);
        request.setLighting(false);
        request.setHeight((short) 300);
        request.setMarking(CourtMarking.MULTI_SPORT);
        Court expectedCourt = new Court(courtId, "Updated Court", (short) 2, CourtType.OUTDOOR,
                CourtConfiguration.ONE_HOOP, CourtMaterial.RUBBER, false, (short) 300,
                CourtMarking.MULTI_SPORT, List.of(currentPhoto));

        Court result = assertDoesNotThrow(() -> courtUpdater.update(request, Map.of(courtId, currentCourt), Map.of()));

        assertEquals(expectedCourt, result);
        verifyNoInteractions(photoUpdater);
    }

    @Test
    public void shouldReplaceCurrentValueWithNullWhenNullableFieldSpecified() {
        UUID courtId = UUID.randomUUID();
        Photo currentPhoto = photo(
                UUID.randomUUID(), "photo.jpg", "image/jpeg", 100L, (short) 1);
        Court currentCourt = court(courtId, List.of(currentPhoto));
        UpdateCourtRequest request = updateRequest(courtId);
        request.setHeight(null);
        Court expectedCourt = new Court(courtId, "Court", (short) 1, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, null,
                CourtMarking.BASKETBALL_ONLY, List.of(currentPhoto));

        Court result = assertDoesNotThrow(() -> courtUpdater.update(request, Map.of(courtId, currentCourt), Map.of()));

        assertEquals(expectedCourt, result);
        verifyNoInteractions(photoUpdater);
    }

    @Test
    public void shouldPropagateExceptionAndStopProcessingWhenPhotoUpdateFails() {
        UUID courtId = UUID.randomUUID();
        UUID currentPhotoId = UUID.randomUUID();
        UUID temporaryPhotoId = UUID.randomUUID();
        Photo currentPhoto = photo(
                currentPhotoId, "photo.jpg", "image/jpeg", 100L, (short) 1);
        Court currentCourt = court(courtId, List.of(currentPhoto));
        Map<UUID, Photo> currentPhotosById = Map.of(currentPhotoId, currentPhoto);
        PreparedPhotoMetadata metadata =
                new PreparedPhotoMetadata("new-photo.png", "image/png", 200L);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of(temporaryPhotoId, metadata);
        PatchPhotoRequest failingRequest = existingPhotoRequest(currentPhotoId, (short) 1);
        PatchPhotoRequest unprocessedRequest = newPhotoRequest(temporaryPhotoId, (short) 2);
        UpdateCourtRequest request = updateRequest(courtId);
        request.setPhotos(List.of(failingRequest, unprocessedRequest));
        RuntimeException expectedException = new RuntimeException("Photo update failed");
        when(photoUpdater.update(same(failingRequest), eq(currentPhotosById), same(metadataByTempId)))
                .thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> courtUpdater.update(request, Map.of(courtId, currentCourt), metadataByTempId));

        assertSame(expectedException, exception);
        verify(photoUpdater).update(same(failingRequest), eq(currentPhotosById), same(metadataByTempId));
        verify(photoUpdater, never()).update(same(unprocessedRequest), eq(currentPhotosById), same(metadataByTempId));
        verifyNoMoreInteractions(photoUpdater);
    }

    private static UpdateCourtRequest updateRequest(UUID courtId) {
        UpdateCourtRequest request = new UpdateCourtRequest();
        request.setId(courtId);
        return request;
    }

    private static PatchPhotoRequest existingPhotoRequest(UUID photoId, short position) {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setId(photoId);
        request.setPosition(position);
        return request;
    }

    private static PatchPhotoRequest newPhotoRequest(UUID temporaryPhotoId, short position) {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setTempId(temporaryPhotoId);
        request.setPosition(position);
        return request;
    }

    private static Court court(UUID courtId, List<Photo> photos) {
        return new Court(courtId, "Court", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos);
    }

    private static Photo photo(UUID photoId, String name, String mimeType, long sizeBytes, short position) {
        return new Photo(photoId, name, mimeType, sizeBytes, position);
    }
}
