package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.mapper.CourtMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.service.exception.CourtNotFoundException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CourtListUpdaterTest {

    @Mock
    private CourtUpdater courtUpdater;

    @Mock
    private CourtMapper courtMapper;

    @InjectMocks
    private CourtListUpdater courtListUpdater;

    @Test
    public void shouldThrowCourtNotFoundExceptionWhenDeletedCourtDoesNotExist() {
        UUID currentCourtId = UUID.randomUUID();
        UUID missingCourtId = UUID.randomUUID();
        Court currentCourt = court(currentCourtId, "Court", (short) 1);
        PatchCourtsRequest request = patchCourtsRequest(List.of(), List.of(), List.of(missingCourtId));

        CourtNotFoundException exception = assertThrows(CourtNotFoundException.class,
                () -> courtListUpdater.update(List.of(currentCourt), request, Map.of()));

        assertEquals("Could not find court with id: " + missingCourtId, exception.getMessage());
        verifyNoInteractions(courtUpdater, courtMapper);
    }

    @Test
    public void shouldDeleteSpecifiedCourtAndKeepOtherCurrentCourt() {
        UUID remainingCourtId = UUID.randomUUID();
        UUID deletedCourtId = UUID.randomUUID();
        Court remainingCourt = court(remainingCourtId, "Court 1", (short) 1);
        Court deletedCourt = court(deletedCourtId, "Court 2", (short) 2);
        PatchCourtsRequest request = patchCourtsRequest(List.of(), List.of(), List.of(deletedCourtId));

        List<Court> result = assertDoesNotThrow(
                () -> courtListUpdater.update(List.of(remainingCourt, deletedCourt), request, Map.of()));

        List<Court> expectedCourts = List.of(remainingCourt);
        assertCourtsEqualIgnoringOrder(expectedCourts, result);
        verifyNoInteractions(courtUpdater, courtMapper);
    }

    @Test
    public void shouldReplaceSpecifiedCourtWithUpdatedCourt() {
        UUID updatedCourtId = UUID.randomUUID();
        UUID unchangedCourtId = UUID.randomUUID();
        Court currentCourt = court(updatedCourtId, "Court 1", (short) 1);
        Court unchangedCourt = court(unchangedCourtId, "Court 2", (short) 2);
        Map<UUID, Court> currentCourtsById = Map.of(
                updatedCourtId, currentCourt,
                unchangedCourtId, unchangedCourt);
        UpdateCourtRequest updateRequest = updateRequest(updatedCourtId);
        PatchCourtsRequest request = patchCourtsRequest(List.of(), List.of(updateRequest), List.of());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        Court updatedCourt = court(updatedCourtId, "Updated Court", (short) 1);
        when(courtUpdater.update(matchingUpdateRequest(updateRequest), eq(currentCourtsById), eq(metadataByTempId)))
                .thenReturn(updatedCourt);

        List<Court> result = assertDoesNotThrow(() -> courtListUpdater.update(
                List.of(currentCourt, unchangedCourt), request, metadataByTempId));

        List<Court> expectedCourts = List.of(updatedCourt, unchangedCourt);
        assertCourtsEqualIgnoringOrder(expectedCourts, result);
        verify(courtUpdater).update(matchingUpdateRequest(updateRequest), eq(currentCourtsById), eq(metadataByTempId));
        verifyNoMoreInteractions(courtUpdater);
        verifyNoInteractions(courtMapper);
    }

    @Test
    public void shouldAddCourtCreatedByMapper() {
        UUID currentCourtId = UUID.randomUUID();
        Court currentCourt = court(currentCourtId, "Court 1", (short) 1);
        CreateCourtRequest createRequest = createRequest("Court 2", (short) 2);
        PatchCourtsRequest request = patchCourtsRequest(List.of(createRequest), List.of(), List.of());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        Court createdCourt = court(null, "Court 2", (short) 2);
        when(courtMapper.toModel(eq(createRequest), eq(metadataByTempId))).thenReturn(createdCourt);

        List<Court> result = assertDoesNotThrow(
                () -> courtListUpdater.update(List.of(currentCourt), request, metadataByTempId));

        List<Court> expectedCourts = List.of(currentCourt, createdCourt);
        assertCourtsEqualIgnoringOrder(expectedCourts, result);
        verify(courtMapper).toModel(eq(createRequest), eq(metadataByTempId));
        verifyNoMoreInteractions(courtMapper);
        verifyNoInteractions(courtUpdater);
    }

    @Test
    public void shouldApplyAllCourtModifications() {
        UUID unchangedCourtId = UUID.randomUUID();
        UUID updatedCourtId1 = UUID.randomUUID(), updatedCourtId2 = UUID.randomUUID();
        UUID deletedCourtId1 = UUID.randomUUID(), deletedCourtId2 = UUID.randomUUID();
        Court unchangedCourt = court(unchangedCourtId, "Court 1", (short) 1);
        Court currentUpdatedCourt1 = court(updatedCourtId1, "Court 2", (short) 2);
        Court currentUpdatedCourt2 = court(updatedCourtId2, "Court 3", (short) 3);
        Court deletedCourt1 = court(deletedCourtId1, "Court 4", (short) 4);
        Court deletedCourt2 = court(deletedCourtId2, "Court 5", (short) 5);
        List<Court> currentCourts = List.of(unchangedCourt, currentUpdatedCourt1, currentUpdatedCourt2,
                deletedCourt1, deletedCourt2);
        Map<UUID, Court> currentCourtsById = Map.of(
                unchangedCourtId, unchangedCourt,
                updatedCourtId1, currentUpdatedCourt1,
                updatedCourtId2, currentUpdatedCourt2,
                deletedCourtId1, deletedCourt1,
                deletedCourtId2, deletedCourt2);
        UpdateCourtRequest updateRequest1 = updateRequest(updatedCourtId1);
        UpdateCourtRequest updateRequest2 = updateRequest(updatedCourtId2);
        CreateCourtRequest createRequest1 = createRequest("Court 4", (short) 4);
        CreateCourtRequest createRequest2 = createRequest("Court 5", (short) 5);
        PatchCourtsRequest request = patchCourtsRequest(List.of(createRequest1, createRequest2),
                List.of(updateRequest1, updateRequest2), List.of(deletedCourtId1, deletedCourtId2));
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        Court updatedCourt1 = court(updatedCourtId1, "Updated Court 2", (short) 2);
        Court updatedCourt2 = court(updatedCourtId2, "Updated Court 3", (short) 3);
        Court createdCourt1 = court(null, "Court 4", (short) 4);
        Court createdCourt2 = court(null, "Court 5", (short) 5);
        when(courtUpdater.update(matchingUpdateRequest(updateRequest1), eq(currentCourtsById), eq(metadataByTempId)))
                .thenReturn(updatedCourt1);
        when(courtUpdater.update(matchingUpdateRequest(updateRequest2), eq(currentCourtsById), eq(metadataByTempId)))
                .thenReturn(updatedCourt2);
        when(courtMapper.toModel(eq(createRequest1), eq(metadataByTempId))).thenReturn(createdCourt1);
        when(courtMapper.toModel(eq(createRequest2), eq(metadataByTempId))).thenReturn(createdCourt2);

        List<Court> result = assertDoesNotThrow(
                () -> courtListUpdater.update(currentCourts, request, metadataByTempId));

        List<Court> expectedCourts = List.of(
                unchangedCourt, updatedCourt1, updatedCourt2, createdCourt1, createdCourt2);
        assertCourtsEqualIgnoringOrder(expectedCourts, result);
        verify(courtUpdater).update(
                matchingUpdateRequest(updateRequest1), eq(currentCourtsById), eq(metadataByTempId));
        verify(courtUpdater).update(
                matchingUpdateRequest(updateRequest2), eq(currentCourtsById), eq(metadataByTempId));
        verify(courtMapper).toModel(eq(createRequest1), eq(metadataByTempId));
        verify(courtMapper).toModel(eq(createRequest2), eq(metadataByTempId));
        verifyNoMoreInteractions(courtUpdater, courtMapper);
    }

    @Test
    public void shouldKeepCurrentCourtsWhenRequestContainsNoChanges() {
        Court currentCourt = court(UUID.randomUUID(), "Court 1", (short) 1);
        Court otherCurrentCourt = court(UUID.randomUUID(), "Court 2", (short) 2);
        List<Court> currentCourts = List.of(currentCourt, otherCurrentCourt);
        PatchCourtsRequest request = patchCourtsRequest(List.of(), List.of(), List.of());

        List<Court> result = assertDoesNotThrow(() -> courtListUpdater.update(currentCourts, request, Map.of()));

        assertCourtsEqualIgnoringOrder(currentCourts, result);
        verifyNoInteractions(courtUpdater, courtMapper);
    }

    @Test
    public void shouldPropagateExceptionWhenCourtUpdateFails() {
        UUID currentCourtId = UUID.randomUUID();
        Court currentCourt = court(currentCourtId, "Court 1", (short) 1);
        Map<UUID, Court> currentCourtsById = Map.of(currentCourtId, currentCourt);
        UpdateCourtRequest updateRequest = updateRequest(currentCourtId);
        PatchCourtsRequest request = patchCourtsRequest(List.of(), List.of(updateRequest), List.of());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId();
        RuntimeException expectedException = new RuntimeException("Court update failed");
        when(courtUpdater.update(matchingUpdateRequest(updateRequest), eq(currentCourtsById), eq(metadataByTempId)))
                .thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> courtListUpdater.update(List.of(currentCourt), request, metadataByTempId));

        assertSame(expectedException, exception);
        verify(courtUpdater).update(matchingUpdateRequest(updateRequest), eq(currentCourtsById), eq(metadataByTempId));
        verifyNoMoreInteractions(courtUpdater);
        verifyNoInteractions(courtMapper);
    }

    private static PatchCourtsRequest patchCourtsRequest(List<CreateCourtRequest> create,
            List<UpdateCourtRequest> update, List<UUID> delete) {
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setCreate(create);
        request.setUpdate(update);
        request.setDelete(delete);
        return request;
    }

    private static UpdateCourtRequest updateRequest(UUID courtId) {
        UpdateCourtRequest request = new UpdateCourtRequest();
        request.setId(courtId);
        return request;
    }

    private static CreateCourtRequest createRequest(String name, short position) {
        return new CreateCourtRequest(name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of());
    }

    private static Court court(UUID id, String name, short position) {
        return new Court(id, name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of());
    }

    private static UpdateCourtRequest matchingUpdateRequest(UpdateCourtRequest expected) {
        return argThat(actual -> actual != null && Objects.equals(expected.getId(), actual.getId())
                && patchFieldsEqual(expected.getName(), actual.getName())
                && patchFieldsEqual(expected.getPosition(), actual.getPosition())
                && patchFieldsEqual(expected.getType(), actual.getType())
                && patchFieldsEqual(expected.getConfiguration(), actual.getConfiguration())
                && patchFieldsEqual(expected.getMaterial(), actual.getMaterial())
                && patchFieldsEqual(expected.getLighting(), actual.getLighting())
                && patchFieldsEqual(expected.getHeight(), actual.getHeight())
                && patchFieldsEqual(expected.getMarking(), actual.getMarking())
                && patchFieldsEqual(expected.getPhotos(), actual.getPhotos()));
    }

    private static boolean patchFieldsEqual(PatchField<?> expected, PatchField<?> actual) {
        return expected.isPresent() == actual.isPresent()
                && (expected.isEmpty() || Objects.equals(expected.getValue(), actual.getValue()));
    }

    private static void assertCourtsEqualIgnoringOrder(List<Court> expected, List<Court> actual) {
        assertEquals(expected.size(), actual.size());
        assertEquals(new HashSet<>(expected), new HashSet<>(actual));
    }

    private static Map<UUID, PreparedPhotoMetadata> metadataByTempId() {
        return Map.of(UUID.randomUUID(), new PreparedPhotoMetadata("photo.jpg", "image/jpeg", 100L));
    }
}
