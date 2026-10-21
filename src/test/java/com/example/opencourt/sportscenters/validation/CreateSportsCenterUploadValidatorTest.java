package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DayType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class CreateSportsCenterUploadValidatorTest {
    private final CreateSportsCenterUploadValidator createSportsCenterUploadValidator =
            new CreateSportsCenterUploadValidator();

    private CreateDayScheduleRequest createDayScheduleRequest(DayOfWeek dayOfWeek) {
        return new CreateDayScheduleRequest(dayOfWeek, DayType.OPEN_24_HOURS, List.of());
    }

    private CreatePhotoRequest createPhotoRequest(UUID tempId, short position) {
        return new CreatePhotoRequest(tempId, position);
    }

    private CreateCourtRequest createCourtRequest(String name, short position, List<UUID> tempIds) {
        List<CreatePhotoRequest> photos = new ArrayList<>();
        for (short i = 1; i <= tempIds.size(); i++) {
            photos.add(createPhotoRequest(tempIds.get(i - 1), i));
        }

        return new CreateCourtRequest(name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos);
    }

    private CreateSportsCenterRequest createSportsCenterRequest(List<List<UUID>> tempIdGroups) {
        List<CreateCourtRequest> courts = new ArrayList<>();
        for (short i = 1; i <= tempIdGroups.size(); i++) {
            courts.add(createCourtRequest(String.format("name %d", i), i, tempIdGroups.get(i - 1)));
        }

        return new CreateSportsCenterRequest("Center", "Moscow", "Lenina 1",
                List.of(createDayScheduleRequest(DayOfWeek.MONDAY), createDayScheduleRequest(DayOfWeek.FRIDAY)),
                "+79001234589", courts);
    }

    private MultiValueMap<String, MultipartFile> createMapOfFiles(List<String> allTempIdList) {
        MultiValueMap<String, MultipartFile> files = new LinkedMultiValueMap<>();
        for (String tempId : allTempIdList) {
            files.add(tempId, new MockMultipartFile(
                    "name", "file.png", "image/png", new byte[] {1}));
        }
        return files;
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhen1CourtRequestContainsRepetitiveIds() {
        UUID repetitiveId = UUID.randomUUID();
        UUID nonRepetitiveId = UUID.randomUUID();
        List<UUID> tempIds = List.of(repetitiveId, nonRepetitiveId, repetitiveId);
        List<List<UUID>> tempIdGroups = List.of(tempIds);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(
                repetitiveId.toString(), nonRepetitiveId.toString(), UUID.randomUUID().toString());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
        assertEquals("Temporary IDs must be unique in metadata", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenDifferentCourtRequestContainsRepetitiveIds() {
        UUID repetitiveId = UUID.randomUUID();
        UUID nonRepetitiveId1 = UUID.randomUUID();
        UUID nonRepetitiveId2 = UUID.randomUUID();
        List<UUID> tempIds1 = List.of(repetitiveId, nonRepetitiveId1);
        List<UUID> tempIds2 = List.of(repetitiveId, nonRepetitiveId2);
        List<List<UUID>> tempIdGroups = List.of(tempIds1, tempIds2);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(
                repetitiveId.toString(), nonRepetitiveId1.toString(), nonRepetitiveId2.toString(),
                UUID.randomUUID().toString());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
        assertEquals("Temporary IDs must be unique in metadata", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenMapOfFilesContainsRepetitiveIds() {
        UUID tempId = UUID.randomUUID();
        String tempIdLowerCase = tempId.toString().toLowerCase(Locale.ROOT);
        String tempIdUpperCase = tempId.toString().toUpperCase(Locale.ROOT);
        List<UUID> tempIds = List.of(tempId, UUID.randomUUID());
        List<List<UUID>> tempIdGroups = List.of(tempIds);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(tempIdLowerCase, tempIdUpperCase);
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
        assertEquals("Temporary IDs in files must be unique", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenTempIdInMapContains2Files() {
        UUID tempId = UUID.randomUUID();
        List<UUID> tempIds = List.of(tempId, UUID.randomUUID());
        List<List<UUID>> tempIdGroups = List.of(tempIds);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(tempId.toString(), tempId.toString());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
        assertEquals("Temporary ID must have exactly 1 file", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenTempIdsInMetadataNotHave1IdFromFiles() {
        UUID tempId1 = UUID.randomUUID(), tempId2 = UUID.randomUUID(), tempId3 = UUID.randomUUID();
        List<UUID> tempIds = List.of(tempId1, tempId2, tempId3);
        List<List<UUID>> tempIdGroups = List.of(tempIds);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(tempId1.toString(), tempId2.toString());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
        assertEquals("Files must contain all and only temporary IDs from metadata", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenTempIdsInFilesNotHave1IdFromMetadata() {
        UUID tempId1 = UUID.randomUUID(), tempId2 = UUID.randomUUID(), tempId3 = UUID.randomUUID();
        List<UUID> tempIds = List.of(tempId1, tempId2);
        List<List<UUID>> tempIdGroups = List.of(tempIds);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(tempId1.toString(), tempId2.toString(), tempId3.toString());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
        assertEquals("Files must contain all and only temporary IDs from metadata", exception.getMessage());
    }

    @Test
    public void shouldNotThrowExceptionWhenAllDataIsValid() {
        UUID tempId1 = UUID.randomUUID(), tempId2 = UUID.randomUUID(), tempId3 = UUID.randomUUID();
        List<UUID> tempIds = List.of(tempId1, tempId2, tempId3);
        List<List<UUID>> tempIdGroups = List.of(tempIds);
        CreateSportsCenterRequest createSportsCenterRequest = createSportsCenterRequest(tempIdGroups);
        List<String> tempFileIds = List.of(tempId1.toString(), tempId2.toString(), tempId3.toString());
        MultiValueMap<String, MultipartFile> files = createMapOfFiles(tempFileIds);

        assertDoesNotThrow(
                () -> createSportsCenterUploadValidator.checkValidTemporaryIds(createSportsCenterRequest, files));
    }
}
