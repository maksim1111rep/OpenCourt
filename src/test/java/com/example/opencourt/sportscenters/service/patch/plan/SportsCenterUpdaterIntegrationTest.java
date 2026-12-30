package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchCourtsRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchPhotoRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.update.UpdateTimeRangeRequest;
import com.example.opencourt.sportscenters.mapper.CourtMapper;
import com.example.opencourt.sportscenters.mapper.DayScheduleMapper;
import com.example.opencourt.sportscenters.mapper.PhotoMapper;
import com.example.opencourt.sportscenters.mapper.TimeRangeMapper;
import com.example.opencourt.sportscenters.mapper.strategy.DayOffScheduleMappingStrategy;
import com.example.opencourt.sportscenters.mapper.strategy.Open24HoursScheduleMappingStrategy;
import com.example.opencourt.sportscenters.mapper.strategy.WorkDayScheduleMappingStrategy;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.saintPetersburg;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringJUnitConfig(classes = {
        SportsCenterUpdater.class,
        WeekScheduleUpdater.class,
        CourtListUpdater.class,
        CourtUpdater.class,
        PhotoUpdater.class,
        DayScheduleMapper.class,
        CourtMapper.class,
        PhotoMapper.class,
        TimeRangeMapper.class,
        DayOffScheduleMappingStrategy.class,
        Open24HoursScheduleMappingStrategy.class,
        WorkDayScheduleMappingStrategy.class
})
public class SportsCenterUpdaterIntegrationTest {

    @Autowired
    private SportsCenterUpdater sportsCenterUpdater;

    private record SportsCenterUpdateFixture(
            SportsCenter currentSportsCenter,
            PatchSportsCenterRequest request,
            City updatedCity,
            Map<UUID, PreparedPhotoMetadata> metadataByTempId,
            SportsCenter expectedSportsCenter
    ) {
    }

    private record CourtValues(
            String name,
            Short position,
            CourtType type,
            CourtConfiguration configuration,
            CourtMaterial material,
            Boolean lighting,
            Short height,
            CourtMarking marking
    ) {
    }

    @Test
    public void shouldApplyAllChangesUsingRealUpdaterComponents() {
        SportsCenterUpdateFixture fixture = sportsCenterUpdateFixture();

        SportsCenter result = assertDoesNotThrow(() -> sportsCenterUpdater.update(
                fixture.currentSportsCenter(), fixture.request(), fixture.updatedCity(), fixture.metadataByTempId()));

        assertEquals(fixture.expectedSportsCenter(), result);
    }

    private static SportsCenterUpdateFixture sportsCenterUpdateFixture() {
        UUID sportsCenterId = UUID.randomUUID();
        Long sportsCenterVersion = 1L;
        UUID unchangedCourtId = UUID.randomUUID();
        UUID deletedCourtId = UUID.randomUUID();
        UUID updatedCourtId = UUID.randomUUID();
        UUID removedPhotoId = UUID.randomUUID();
        UUID retainedPhotoId = UUID.randomUUID();
        UUID updatedCourtPhotoTempId = UUID.randomUUID();
        UUID createdCourtPhotoTempId = UUID.randomUUID();

        Court unchangedCourt = defaultCourt(unchangedCourtId, "Court 1", (short) 1, List.of());
        Court deletedCourt = defaultCourt(deletedCourtId, "Court 2", (short) 2, List.of());
        Photo removedPhoto = new Photo(removedPhotoId, "removed.jpg", "image/jpeg", 100L, (short) 1);
        String retainedPhotoName = "retained.png", retainedPhotoMimeType = "image/png";
        Long retainedPhotoSizeBytes = 200L;
        Short retainedPhotoCurrentPosition = 2, retainedPhotoUpdatedPosition = 1;
        Photo retainedPhoto = new Photo(retainedPhotoId, retainedPhotoName, retainedPhotoMimeType,
                retainedPhotoSizeBytes, retainedPhotoCurrentPosition);
        Court currentUpdatedCourt = defaultCourt(updatedCourtId, "Court 3", (short) 3,
                List.of(removedPhoto, retainedPhoto));
        WeekSchedule currentWeekSchedule = weekSchedule();
        SportsCenter currentSportsCenter = new SportsCenter(sportsCenterId, sportsCenterVersion, false, 5L, "Center",
                moscow(), "Lenina 1", currentWeekSchedule, "+79001234567",
                List.of(unchangedCourt, deletedCourt, currentUpdatedCourt));

        DayOfWeek open24HoursDay = DayOfWeek.MONDAY;
        DayOfWeek workDay = DayOfWeek.TUESDAY;
        DayOfWeek dayOff = DayOfWeek.WEDNESDAY;
        LocalTime startTime1 = LocalTime.of(9, 0), endTime1 = LocalTime.of(12, 0);
        LocalTime startTime2 = LocalTime.of(13, 0), endTime2 = LocalTime.of(18, 0);
        List<UpdateDayScheduleRequest> scheduleRequests = List.of(
                new UpdateDayScheduleRequest(open24HoursDay, DayType.OPEN_24_HOURS, List.of()),
                new UpdateDayScheduleRequest(workDay, DayType.WORK_DAY, List.of(
                        new UpdateTimeRangeRequest(startTime1, endTime1),
                        new UpdateTimeRangeRequest(startTime2, endTime2))),
                new UpdateDayScheduleRequest(dayOff, DayType.DAY_OFF, List.of()));

        String updatedCourtPhotoName = "updated-court.webp", updatedCourtPhotoMimeType = "image/webp";
        Long updatedCourtPhotoSizeBytes = 300L;
        Short updatedCourtPhotoPosition = 2;
        PreparedPhotoMetadata updatedCourtPhotoMetadata = new PreparedPhotoMetadata(
                updatedCourtPhotoName, updatedCourtPhotoMimeType, updatedCourtPhotoSizeBytes);
        PatchPhotoRequest retainedPhotoRequest = photoRequestById(retainedPhotoId, retainedPhotoUpdatedPosition);
        PatchPhotoRequest updatedCourtPhotoRequest = photoRequestByTempId(
                updatedCourtPhotoTempId, updatedCourtPhotoPosition);
        CourtValues updatedCourtValues = new CourtValues("Updated Court", (short) 2, CourtType.OUTDOOR,
                CourtConfiguration.ONE_HOOP, CourtMaterial.RUBBER, false, (short) 300, CourtMarking.MULTI_SPORT);
        UpdateCourtRequest updateCourtRequest = updateCourtRequest(updatedCourtId, updatedCourtValues,
                List.of(retainedPhotoRequest, updatedCourtPhotoRequest));

        String createdCourtPhotoName = "created-court.jpg", createdCourtPhotoMimeType = "image/jpeg";
        Long createdCourtPhotoSizeBytes = 400L;
        Short createdCourtPhotoPosition = 1;
        PreparedPhotoMetadata createdCourtPhotoMetadata = new PreparedPhotoMetadata(
                createdCourtPhotoName, createdCourtPhotoMimeType, createdCourtPhotoSizeBytes);
        CourtValues createdCourtValues = new CourtValues("Created Court", (short) 3, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, (short) 305,
                CourtMarking.BASKETBALL_ONLY);
        CreatePhotoRequest createPhotoRequest = new CreatePhotoRequest(
                createdCourtPhotoTempId, createdCourtPhotoPosition);
        CreateCourtRequest createCourtRequest = createCourtRequest(createdCourtValues, List.of(createPhotoRequest));
        PatchCourtsRequest patchCourtsRequest = patchCourtsRequest(
                createCourtRequest, updateCourtRequest, deletedCourtId);

        String updatedName = "Updated Center";
        City updatedCity = saintPetersburg();
        String updatedAddress = "Nevsky 1", updatedPhone = "+79001234568";
        PatchSportsCenterRequest request = patchSportsCenterRequest(updatedName, updatedCity.id(), updatedAddress,
                updatedPhone, scheduleRequests, patchCourtsRequest);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of(
                updatedCourtPhotoTempId, updatedCourtPhotoMetadata,
                createdCourtPhotoTempId, createdCourtPhotoMetadata);

        Map<DayOfWeek, DaySchedule> expectedScheduleByDay = new HashMap<>(currentWeekSchedule.schedule());
        expectedScheduleByDay.put(open24HoursDay, new DayScheduleOpen24Hours(null));
        expectedScheduleByDay.put(workDay, new DayScheduleWorkDay(null, List.of(
                new TimeRange(null, startTime1, endTime1), new TimeRange(null, startTime2, endTime2))));
        expectedScheduleByDay.put(dayOff, new DayScheduleDayOff(null));
        WeekSchedule expectedWeekSchedule = new WeekSchedule(expectedScheduleByDay);
        Photo expectedRetainedPhoto = new Photo(retainedPhotoId, retainedPhotoName, retainedPhotoMimeType,
                retainedPhotoSizeBytes, retainedPhotoUpdatedPosition);
        Photo expectedUpdatedCourtPhoto = new Photo(null, updatedCourtPhotoName, updatedCourtPhotoMimeType,
                updatedCourtPhotoSizeBytes, updatedCourtPhotoPosition);
        Court expectedUpdatedCourt = court(updatedCourtId, updatedCourtValues,
                List.of(expectedRetainedPhoto, expectedUpdatedCourtPhoto));
        Photo expectedCreatedCourtPhoto = new Photo(null, createdCourtPhotoName, createdCourtPhotoMimeType,
                createdCourtPhotoSizeBytes, createdCourtPhotoPosition);
        Court expectedCreatedCourt = court(null, createdCourtValues, List.of(expectedCreatedCourtPhoto));
        SportsCenter expectedSportsCenter = new SportsCenter(sportsCenterId, sportsCenterVersion, false, 5L,
                updatedName, updatedCity, updatedAddress, expectedWeekSchedule, updatedPhone,
                List.of(unchangedCourt, expectedUpdatedCourt, expectedCreatedCourt));

        return new SportsCenterUpdateFixture(
                currentSportsCenter, request, updatedCity, metadataByTempId, expectedSportsCenter);
    }

    private static PatchSportsCenterRequest patchSportsCenterRequest(String name, UUID cityId, String address,
            String phone, List<UpdateDayScheduleRequest> scheduleRequests, PatchCourtsRequest courtsRequest) {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(name);
        request.setCityId(cityId);
        request.setAddress(address);
        request.setWeekSchedule(scheduleRequests);
        request.setPhone(phone);
        request.setCourts(courtsRequest);
        return request;
    }

    private static PatchCourtsRequest patchCourtsRequest(CreateCourtRequest createRequest,
            UpdateCourtRequest updateRequest, UUID deletedCourtId) {
        PatchCourtsRequest request = new PatchCourtsRequest();
        request.setCreate(List.of(createRequest));
        request.setUpdate(List.of(updateRequest));
        request.setDelete(List.of(deletedCourtId));
        return request;
    }

    private static UpdateCourtRequest updateCourtRequest(UUID courtId, CourtValues values,
            List<PatchPhotoRequest> photos) {
        UpdateCourtRequest request = new UpdateCourtRequest();
        request.setId(courtId);
        request.setName(values.name());
        request.setPosition(values.position());
        request.setType(values.type());
        request.setConfiguration(values.configuration());
        request.setMaterial(values.material());
        request.setLighting(values.lighting());
        request.setHeight(values.height());
        request.setMarking(values.marking());
        request.setPhotos(photos);
        return request;
    }

    private static CreateCourtRequest createCourtRequest(CourtValues values, List<CreatePhotoRequest> photos) {
        return new CreateCourtRequest(values.name(), values.position(), values.type(), values.configuration(),
                values.material(), values.lighting(), values.height(), values.marking(), photos);
    }

    private static PatchPhotoRequest photoRequestById(UUID photoId, short position) {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setId(photoId);
        request.setPosition(position);
        return request;
    }

    private static PatchPhotoRequest photoRequestByTempId(UUID tempId, short position) {
        PatchPhotoRequest request = new PatchPhotoRequest();
        request.setTempId(tempId);
        request.setPosition(position);
        return request;
    }

    private static Court defaultCourt(UUID id, String name, short position, List<Photo> photos) {
        CourtValues values = new CourtValues(name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY);
        return court(id, values, photos);
    }

    private static Court court(UUID id, CourtValues values, List<Photo> photos) {
        return new Court(id, values.name(), values.position(), values.type(), values.configuration(),
                values.material(), values.lighting(), values.height(), values.marking(), photos);
    }

    private static WeekSchedule weekSchedule() {
        return new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(UUID.randomUUID()),
                DayOfWeek.WEDNESDAY, new DayScheduleOpen24Hours(UUID.randomUUID()),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SATURDAY, new DayScheduleOpen24Hours(UUID.randomUUID()),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(UUID.randomUUID())));
    }
}
