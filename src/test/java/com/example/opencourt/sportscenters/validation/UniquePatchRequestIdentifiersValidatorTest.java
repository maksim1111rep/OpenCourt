package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class UniquePatchRequestIdentifiersValidatorTest {

    private static final String DUPLICATE_COURT_IDS_MESSAGE =
            "Court IDs in patch request must be unique";
    private static final String DUPLICATE_PHOTO_IDS_MESSAGE =
            "Existing photo IDs in patch request must be unique";

    private final UniquePatchRequestIdentifiersValidator validator =
            new UniquePatchRequestIdentifiersValidator();

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenUpdateContainsDuplicateCourtIds() {
        UUID courtId = UUID.randomUUID();
        PatchSportsCenterRequest request = createRequest(
                List.of(updateCourt(courtId), updateCourt(courtId)), List.of());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> validator.validate(request));

        assertEquals(DUPLICATE_COURT_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenDeleteContainsDuplicateCourtIds() {
        UUID courtId = UUID.randomUUID();
        PatchSportsCenterRequest request = createRequest(List.of(), List.of(courtId, courtId));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> validator.validate(request));

        assertEquals(DUPLICATE_COURT_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenUpdateAndDeleteContainSameCourtId() {
        UUID courtId = UUID.randomUUID();
        PatchSportsCenterRequest request = createRequest(
                List.of(updateCourt(courtId)), List.of(courtId));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> validator.validate(request));

        assertEquals(DUPLICATE_COURT_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenCourtContainsDuplicateExistingPhotoIds() {
        UUID photoId = UUID.randomUUID();
        UpdateCourtRequest courtRequest = updateCourt(
                UUID.randomUUID(), List.of(existingPhoto(photoId, (short) 1),
                        existingPhoto(photoId, (short) 2)));
        PatchSportsCenterRequest request = createRequest(List.of(courtRequest), List.of());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> validator.validate(request));

        assertEquals(DUPLICATE_PHOTO_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenDifferentCourtsContainSameExistingPhotoId() {
        UUID photoId = UUID.randomUUID();
        UpdateCourtRequest courtRequest1 = updateCourt(
                UUID.randomUUID(), List.of(existingPhoto(photoId, (short) 1)));
        UpdateCourtRequest courtRequest2 = updateCourt(
                UUID.randomUUID(), List.of(existingPhoto(photoId, (short) 1)));
        PatchSportsCenterRequest request = createRequest(
                List.of(courtRequest1, courtRequest2), List.of());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> validator.validate(request));

        assertEquals(DUPLICATE_PHOTO_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldNotThrowExceptionWhenIdentifiersAreUnique() {
        UpdateCourtRequest courtRequest1 = updateCourt(
                UUID.randomUUID(), List.of(existingPhoto(UUID.randomUUID(), (short) 1)));
        UpdateCourtRequest courtRequest2 = updateCourt(
                UUID.randomUUID(), List.of(existingPhoto(UUID.randomUUID(), (short) 1)));
        PatchSportsCenterRequest request = createRequest(
                List.of(courtRequest1, courtRequest2), List.of(UUID.randomUUID()));

        assertDoesNotThrow(() -> validator.validate(request));
    }

    @Test
    public void shouldNotThrowExceptionWhenRequestDoesNotContainCourts() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();

        assertDoesNotThrow(() -> validator.validate(request));
    }

    @Test
    public void shouldNotThrowExceptionWhenUpdatedCourtDoesNotContainPhotos() {
        PatchSportsCenterRequest request = createRequest(
                List.of(updateCourt(UUID.randomUUID())), List.of());

        assertDoesNotThrow(() -> validator.validate(request));
    }

    @Test
    public void shouldNotThrowExceptionWhenTemporaryPhotoIdsRepeat() {
        UUID temporaryPhotoId = UUID.randomUUID();
        UpdateCourtRequest courtRequest1 = updateCourt(
                UUID.randomUUID(), List.of(temporaryPhoto(temporaryPhotoId, (short) 1)));
        UpdateCourtRequest courtRequest2 = updateCourt(
                UUID.randomUUID(), List.of(temporaryPhoto(temporaryPhotoId, (short) 1)));
        PatchSportsCenterRequest request = createRequest(
                List.of(courtRequest1, courtRequest2), List.of());

        assertDoesNotThrow(() -> validator.validate(request));
    }

    private PatchSportsCenterRequest createRequest(
            List<UpdateCourtRequest> update, List<UUID> delete
    ) {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setUpdate(update);
        courtsRequest.setDelete(delete);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);
        return request;
    }

    private UpdateCourtRequest updateCourt(UUID courtId) {
        UpdateCourtRequest request = new UpdateCourtRequest();
        request.setId(courtId);
        return request;
    }

    private UpdateCourtRequest updateCourt(UUID courtId, List<PatchPhotoRequest> photos) {
        UpdateCourtRequest request = updateCourt(courtId);
        request.setPhotos(photos);
        return request;
    }

    private PatchPhotoRequest existingPhoto(UUID photoId, short position) {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setId(photoId);
        request.setPosition(position);
        return request;
    }

    private PatchPhotoRequest temporaryPhoto(UUID temporaryPhotoId, short position) {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setTempId(temporaryPhotoId);
        request.setPosition(position);
        return request;
    }
}
