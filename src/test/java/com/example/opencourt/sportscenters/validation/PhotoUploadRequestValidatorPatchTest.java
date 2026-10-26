package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class PhotoUploadRequestValidatorPatchTest {
    private static final String DUPLICATE_IDS_MESSAGE = "Temporary IDs must be unique in metadata";
    private static final String FILES_MISMATCH_MESSAGE =
            "Files must contain all and only temporary IDs from metadata";

    private final PhotoUploadRequestValidator photoUploadRequestValidator =
            new PhotoUploadRequestValidator();

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenCreateCourtsContainRepetitiveTemporaryIds() {
        UUID repetitiveId = UUID.randomUUID();
        CreateCourtRequest courtRequest = createCourtRequest(List.of(repetitiveId, repetitiveId));
        PatchSportsCenterRequest request = createPatchRequest(
                List.of(courtRequest), List.of());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(List.of(repetitiveId));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> photoUploadRequestValidator.validate(request, files));

        assertEquals(DUPLICATE_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenUpdatedCourtsContainRepetitiveTemporaryIds() {
        UUID repetitiveId = UUID.randomUUID();
        UpdateCourtRequest courtRequest = createUpdateCourtRequest(List.of(
                createNewPhotoRequest(repetitiveId, (short) 1),
                createNewPhotoRequest(repetitiveId, (short) 2)));
        PatchSportsCenterRequest request = createPatchRequest(
                List.of(), List.of(courtRequest));
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(List.of(repetitiveId));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> photoUploadRequestValidator.validate(request, files));

        assertEquals(DUPLICATE_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenCreateAndUpdateContainSameTemporaryId() {
        UUID repetitiveId = UUID.randomUUID();
        CreateCourtRequest createCourtRequest = createCourtRequest(List.of(repetitiveId));
        UpdateCourtRequest updateCourtRequest = createUpdateCourtRequest(
                List.of(createNewPhotoRequest(repetitiveId, (short) 1)));
        PatchSportsCenterRequest request = createPatchRequest(
                List.of(createCourtRequest), List.of(updateCourtRequest));
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(List.of(repetitiveId));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> photoUploadRequestValidator.validate(request, files));

        assertEquals(DUPLICATE_IDS_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldNotThrowExceptionWhenFullPatchRequestIsValid() {
        UUID createdCourtPhotoTemporaryId = UUID.randomUUID();
        UUID updatedCourtPhotoTemporaryId = UUID.randomUUID();
        CreateCourtRequest createCourtRequest = createCourtRequest(List.of(createdCourtPhotoTemporaryId));
        UpdateCourtRequest updateCourtRequest = createUpdateCourtRequest(List.of(
                createExistingPhotoRequest(UUID.randomUUID(), (short) 1),
                createNewPhotoRequest(updatedCourtPhotoTemporaryId, (short) 2)));
        PatchSportsCenterRequest request = createPatchRequest(
                List.of(createCourtRequest), List.of(updateCourtRequest));
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(List.of(
                createdCourtPhotoTemporaryId, updatedCourtPhotoTemporaryId));

        assertDoesNotThrow(() -> photoUploadRequestValidator.validate(request, files));
    }

    @Test
    public void shouldNotThrowExceptionWhenPatchRequestIsEmpty() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();

        assertDoesNotThrow(() -> photoUploadRequestValidator.validate(request, files));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenFilesContainExtraTemporaryId() {
        UUID metadataTemporaryId = UUID.randomUUID();
        UUID extraFileTemporaryId = UUID.randomUUID();
        PatchSportsCenterRequest request = createPatchRequest(
                List.of(createCourtRequest(List.of(metadataTemporaryId))), List.of());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(List.of(
                metadataTemporaryId, extraFileTemporaryId));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> photoUploadRequestValidator.validate(request, files));

        assertEquals(FILES_MISMATCH_MESSAGE, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenFileForTemporaryIdIsMissing() {
        UUID temporaryIdWithoutFile = UUID.randomUUID();
        PatchSportsCenterRequest request = createPatchRequest(
                List.of(createCourtRequest(List.of(temporaryIdWithoutFile))), List.of());
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> photoUploadRequestValidator.validate(request, files));

        assertEquals(FILES_MISMATCH_MESSAGE, exception.getMessage());
    }

    private static PatchSportsCenterRequest createPatchRequest(
            List<CreateCourtRequest> create,
            List<UpdateCourtRequest> update
    ) {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setCreate(create);
        courtsRequest.setUpdate(update);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);
        return request;
    }

    private static CreateCourtRequest createCourtRequest(List<UUID> temporaryIds) {
        List<CreatePhotoRequest> photoRequests = new ArrayList<>();
        for (short position = 1; position <= temporaryIds.size(); position++) {
            photoRequests.add(new CreatePhotoRequest(temporaryIds.get(position - 1), position));
        }
        return new CreateCourtRequest(
                "Court", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                photoRequests);
    }

    private static UpdateCourtRequest createUpdateCourtRequest(List<PatchPhotoRequest> photoRequests) {
        UpdateCourtRequest courtRequest = new UpdateCourtRequest();
        courtRequest.setId(UUID.randomUUID());
        courtRequest.setPhotos(photoRequests);
        return courtRequest;
    }

    private static PatchPhotoRequest createExistingPhotoRequest(UUID photoId, short position) {
        PatchPhotoRequest photoRequest = new PatchPhotoRequest();
        photoRequest.setId(photoId);
        photoRequest.setPosition(position);
        return photoRequest;
    }

    private static PatchPhotoRequest createNewPhotoRequest(UUID temporaryId, short position) {
        PatchPhotoRequest photoRequest = new PatchPhotoRequest();
        photoRequest.setTempId(temporaryId);
        photoRequest.setPosition(position);
        return photoRequest;
    }

    private static MultiValueMap<String, MultipartFile> createMapOfFiles(List<UUID> temporaryIds) {
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        for (UUID temporaryId : temporaryIds) {
            files.add(temporaryId.toString(), new MockMultipartFile(
                    temporaryId.toString(), "photo.jpg", "image/jpeg", new byte[]{1}));
        }
        return files;
    }
}
