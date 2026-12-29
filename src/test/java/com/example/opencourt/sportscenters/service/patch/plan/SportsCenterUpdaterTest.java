package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.saintPetersburg;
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
public class SportsCenterUpdaterTest {

    @Mock
    private WeekScheduleUpdater weekScheduleUpdater;

    @Mock
    private CourtListUpdater courtListUpdater;

    @InjectMocks
    private SportsCenterUpdater sportsCenterUpdater;

    @Test
    public void shouldApplyPresentBasicFieldsAndKeepAbsentFields() {
        SportsCenter currentSportsCenter = sportsCenter();
        String updatedName = "Updated Center";
        String updatedAddress = "Tverskaya 1";
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(updatedName);
        request.setAddress(updatedAddress);
        SportsCenter expectedSportsCenter = new SportsCenter(currentSportsCenter.id(), currentSportsCenter.version(),
                true, currentSportsCenter.ownerId(), updatedName, currentSportsCenter.city(), updatedAddress,
                currentSportsCenter.weekSchedule(),
                currentSportsCenter.phone(), currentSportsCenter.courts());

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(), Map.of()));

        assertEquals(expectedSportsCenter, result);
        verifyNoInteractions(weekScheduleUpdater, courtListUpdater);
    }

    @Test
    public void shouldUseUpdatedWeekScheduleWhenRequestContainsWeekSchedule() {
        SportsCenter currentSportsCenter = sportsCenter();
        List<UpdateDayScheduleRequest> updateRequests = weekScheduleUpdateRequests();
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(updateRequests);
        WeekSchedule updatedWeekSchedule = weekSchedule(
                new DayScheduleOpen24Hours(null), new DayScheduleOpen24Hours(null));
        when(weekScheduleUpdater.update(eq(currentSportsCenter.weekSchedule()), eq(updateRequests)))
                .thenReturn(updatedWeekSchedule);
        SportsCenter expectedSportsCenter = new SportsCenter(currentSportsCenter.id(), currentSportsCenter.version(),
                true, currentSportsCenter.ownerId(), currentSportsCenter.name(), currentSportsCenter.city(),
                currentSportsCenter.address(),
                updatedWeekSchedule, currentSportsCenter.phone(), currentSportsCenter.courts());

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(), Map.of()));

        assertEquals(expectedSportsCenter, result);
        verify(weekScheduleUpdater).update(eq(currentSportsCenter.weekSchedule()), eq(updateRequests));
        verifyNoMoreInteractions(weekScheduleUpdater);
        verifyNoInteractions(courtListUpdater);
    }

    @Test
    public void shouldUseUpdatedCourtsWhenRequestContainsCourts() {
        SportsCenter currentSportsCenter = sportsCenter();
        UUID deletedCourtId = currentSportsCenter.courts().getLast().id();
        PatchCourtsRequest patchCourtsRequest = deleteCourtRequest(deletedCourtId);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(patchCourtsRequest);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of();
        List<Court> updatedCourts = List.of(currentSportsCenter.courts().getFirst());
        when(courtListUpdater.update(eq(currentSportsCenter.courts()),
                matchingPatchCourtsRequest(patchCourtsRequest), eq(metadataByTempId))).thenReturn(updatedCourts);
        SportsCenter expectedSportsCenter = new SportsCenter(currentSportsCenter.id(), currentSportsCenter.version(),
                true, currentSportsCenter.ownerId(), currentSportsCenter.name(), currentSportsCenter.city(),
                currentSportsCenter.address(),
                currentSportsCenter.weekSchedule(), currentSportsCenter.phone(), updatedCourts);

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(),
                        metadataByTempId));

        assertEquals(expectedSportsCenter, result);
        verify(courtListUpdater).update(eq(currentSportsCenter.courts()),
                matchingPatchCourtsRequest(patchCourtsRequest), eq(metadataByTempId));
        verifyNoMoreInteractions(courtListUpdater);
        verifyNoInteractions(weekScheduleUpdater);
    }

    @Test
    public void shouldApplyAllSportsCenterChanges() {
        SportsCenter currentSportsCenter = sportsCenter();
        String updatedName = "Updated Center";
        City updatedCity = saintPetersburg();
        String updatedAddress = "Nevsky 1", updatedPhone = "+79001234568";
        List<UpdateDayScheduleRequest> scheduleRequests = weekScheduleUpdateRequests();
        UUID deletedCourtId = currentSportsCenter.courts().getLast().id();
        UUID tempId = UUID.randomUUID();
        PatchCourtsRequest patchCourtsRequest = replaceCourtRequest(deletedCourtId, tempId);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(updatedName);
        request.setCityId(updatedCity.id());
        request.setAddress(updatedAddress);
        request.setPhone(updatedPhone);
        request.setWeekSchedule(scheduleRequests);
        request.setCourts(patchCourtsRequest);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = metadataByTempId(tempId);
        WeekSchedule updatedWeekSchedule = weekSchedule(
                new DayScheduleOpen24Hours(null), new DayScheduleOpen24Hours(null));
        List<Court> updatedCourts = List.of(
                currentSportsCenter.courts().getFirst(), createdCourt(metadataByTempId.get(tempId)));
        when(weekScheduleUpdater.update(eq(currentSportsCenter.weekSchedule()), eq(scheduleRequests)))
                .thenReturn(updatedWeekSchedule);
        when(courtListUpdater.update(eq(currentSportsCenter.courts()),
                matchingPatchCourtsRequest(patchCourtsRequest), eq(metadataByTempId))).thenReturn(updatedCourts);
        SportsCenter expectedSportsCenter = new SportsCenter(currentSportsCenter.id(), currentSportsCenter.version(),
                true, currentSportsCenter.ownerId(), updatedName, updatedCity, updatedAddress, updatedWeekSchedule,
                updatedPhone, updatedCourts);

        SportsCenter result = assertDoesNotThrow(
                () -> sportsCenterUpdater.update(currentSportsCenter, request, updatedCity, metadataByTempId));

        assertEquals(expectedSportsCenter, result);
        verify(weekScheduleUpdater).update(eq(currentSportsCenter.weekSchedule()), eq(scheduleRequests));
        verify(courtListUpdater).update(eq(currentSportsCenter.courts()),
                matchingPatchCourtsRequest(patchCourtsRequest), eq(metadataByTempId));
        verifyNoMoreInteractions(weekScheduleUpdater, courtListUpdater);
    }

    @Test
    public void shouldPropagateExceptionWhenWeekScheduleUpdateFails() {
        SportsCenter currentSportsCenter = sportsCenter();
        List<UpdateDayScheduleRequest> updateRequests = weekScheduleUpdateRequests();
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(updateRequests);
        RuntimeException expectedException = new RuntimeException("Week schedule update failed");
        when(weekScheduleUpdater.update(eq(currentSportsCenter.weekSchedule()), eq(updateRequests)))
                .thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(), Map.of()));

        assertSame(expectedException, exception);
        verify(weekScheduleUpdater).update(eq(currentSportsCenter.weekSchedule()), eq(updateRequests));
        verifyNoMoreInteractions(weekScheduleUpdater);
        verifyNoInteractions(courtListUpdater);
    }

    @Test
    public void shouldPropagateExceptionWhenCourtListUpdateFails() {
        SportsCenter currentSportsCenter = sportsCenter();
        UUID deletedCourtId = currentSportsCenter.courts().getLast().id();
        PatchCourtsRequest patchCourtsRequest = deleteCourtRequest(deletedCourtId);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(patchCourtsRequest);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of();
        RuntimeException expectedException = new RuntimeException("Court list update failed");
        when(courtListUpdater.update(eq(currentSportsCenter.courts()),
                matchingPatchCourtsRequest(patchCourtsRequest), eq(metadataByTempId))).thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterUpdater.update(currentSportsCenter, request, currentSportsCenter.city(),
                        metadataByTempId));

        assertSame(expectedException, exception);
        verify(courtListUpdater).update(eq(currentSportsCenter.courts()),
                matchingPatchCourtsRequest(patchCourtsRequest), eq(metadataByTempId));
        verifyNoMoreInteractions(courtListUpdater);
        verifyNoInteractions(weekScheduleUpdater);
    }

    private static SportsCenter sportsCenter() {
        List<Court> courts = List.of(
                court(UUID.randomUUID(), "Court 1", (short) 1),
                court(UUID.randomUUID(), "Court 2", (short) 2));
        return new SportsCenter(UUID.randomUUID(), 1L, true, 5L, "Center", moscow(), "Lenina 1",
                weekSchedule(new DayScheduleDayOff(null), new DayScheduleDayOff(null)),
                "+79001234567", courts);
    }

    private static WeekSchedule weekSchedule(DaySchedule mondaySchedule, DaySchedule tuesdaySchedule) {
        return new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, mondaySchedule,
                DayOfWeek.TUESDAY, tuesdaySchedule,
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(null),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(null)));
    }

    private static List<UpdateDayScheduleRequest> weekScheduleUpdateRequests() {
        return List.of(
                new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.OPEN_24_HOURS, List.of()),
                new UpdateDayScheduleRequest(DayOfWeek.TUESDAY, DayType.OPEN_24_HOURS, List.of()));
    }

    private static Court court(UUID id, String name, short position) {
        return new Court(id, name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of());
    }

    private static Court createdCourt(PreparedPhotoMetadata metadata) {
        Photo photo = new Photo(null, metadata.name(), metadata.mimeType(), metadata.sizeBytes(), (short) 1);
        return new Court(null, "Created Court", (short) 2, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of(photo));
    }

    private static PatchCourtsRequest deleteCourtRequest(UUID deletedCourtId) {
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setDelete(List.of(deletedCourtId));
        return request;
    }

    private static PatchCourtsRequest replaceCourtRequest(UUID deletedCourtId, UUID tempId) {
        CreateCourtRequest createRequest = new CreateCourtRequest("Created Court", (short) 2, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, (short) 305,
                CourtMarking.BASKETBALL_ONLY, List.of(new CreatePhotoRequest(tempId, (short) 1)));
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setCreate(List.of(createRequest));
        request.setDelete(List.of(deletedCourtId));
        return request;
    }

    private static PatchCourtsRequest matchingPatchCourtsRequest(PatchCourtsRequest expected) {
        return argThat(actual -> actual != null && Objects.equals(expected.getCreate(), actual.getCreate())
                && Objects.equals(expected.getUpdate(), actual.getUpdate())
                && Objects.equals(expected.getDelete(), actual.getDelete()));
    }

    private static Map<UUID, PreparedPhotoMetadata> metadataByTempId(UUID tempId) {
        return Map.of(tempId, new PreparedPhotoMetadata("photo.jpg", "image/jpeg", 100L));
    }
}
