package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.*;
import com.example.opencourt.sportscenters.courts.model.*;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class SportsCenterMapperIntegrationTest {
    private final SportsCenterMapper sportsCenterMapper;

    @Autowired
    public SportsCenterMapperIntegrationTest(SportsCenterMapper sportsCenterMapper) {
        this.sportsCenterMapper = sportsCenterMapper;
    }

    private record SportsCenterData(
            CreateSportsCenterRequest sportsCenterRequest,
            SportsCenter sportsCenterModel
    ) {}

    private record DayScheduleData(
            List<CreateDayScheduleRequest> dayScheduleRequests,
            Map<DayOfWeek, DaySchedule> dayScheduleMap
    ) {
    }

    private record CourtsData(
            List<CreateCourtRequest> courtRequests,
            List<Court> courtModels
    ) {
    }

    private record PhotoData(
            List<CreatePhotoRequest> photoRequests,
            List<Photo> photoModels,
            Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest
    ) {
    }

    private record TimeRangeData(
            List<CreateTimeRangeRequest> timeRangeRequests,
            List<TimeRange> timeRanges
    ) {
    }

    private TimeRangeData createTimeRangeData() {
        List<CreateTimeRangeRequest> timeRangeRequests = List.of(
                new CreateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(2, 10)),
                new CreateTimeRangeRequest(LocalTime.of(10, 10), LocalTime.of(20, 10)));
        List<TimeRange> timeRanges = List.of(
                new TimeRange(null, LocalTime.of(1, 10), LocalTime.of(2, 10)),
                new TimeRange(null, LocalTime.of(10, 10), LocalTime.of(20, 10)));
        return new TimeRangeData(timeRangeRequests, timeRanges);
    }

    private DayScheduleData createDayScheduleData(TimeRangeData timeRangeData) {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.WORK_DAY, timeRangeData.timeRangeRequests),
                new CreateDayScheduleRequest(DayOfWeek.TUESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.WEDNESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.THURSDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.FRIDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SATURDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SUNDAY, DayType.OPEN_24_HOURS, List.of()));
        Map<DayOfWeek, DaySchedule> dayScheduleMap = Map.of(
                DayOfWeek.MONDAY, new DayScheduleWorkDay(null, timeRangeData.timeRanges),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleOpen24Hours(null),
                DayOfWeek.FRIDAY, new DayScheduleOpen24Hours(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleOpen24Hours(null)
        );
        return new DayScheduleData(dayScheduleRequests, dayScheduleMap);
    }

    private PhotoData createPhotoData() {
        UUID uuid1 = UUID.randomUUID(), uuid2 = UUID.randomUUID();
        List<CreatePhotoRequest> photoRequests = List.of(
                new CreatePhotoRequest(uuid1, (short) 1),
                new CreatePhotoRequest(uuid2, (short) 2));
        PreparedPhotoUpload preparedPhotoUpload1 = new PreparedPhotoUpload(
                uuid1, "photo1.jpg", "image/jpeg", 1L, new byte[]{1});
        PreparedPhotoUpload preparedPhotoUpload2 = new PreparedPhotoUpload(
                uuid2, "photo2.png", "image/png", 3L, new byte[] {1, 2, 3});
        Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest = Map.of(
                photoRequests.get(0), preparedPhotoUpload1,
                photoRequests.get(1), preparedPhotoUpload2);
        List<Photo> photoModels = List.of(
                new Photo(null, preparedPhotoUpload1.name(), preparedPhotoUpload1.mimeType(),
                        preparedPhotoUpload1.sizeBytes(), photoRequests.get(0).position()),
                new Photo(null, preparedPhotoUpload2.name(), preparedPhotoUpload2.mimeType(),
                        preparedPhotoUpload2.sizeBytes(), photoRequests.get(1).position())
        );
        return new PhotoData(photoRequests, photoModels, preparedUploadByPhotoRequest);
    }

    private CourtsData createCourtsData(PhotoData photoData) {
        List<CreateCourtRequest> courtRequests = List.of(
                new CreateCourtRequest("Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                        photoData.photoRequests),
                new CreateCourtRequest("Court 2", (short) 2, null, null, null,
                        null, (short) 295, null, List.of()));
        List<Court> courtModels = List.of(
                new Court(null, "Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                        photoData.photoModels),
                new Court(null, "Court 2", (short) 2, null, null, null,
                        null, (short) 295, null, List.of()));
        return new CourtsData(courtRequests, courtModels);
    }

    private SportsCenterData createSportsCenterData(DayScheduleData dayScheduleData, CourtsData courtsData) {
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                "Center", "Moscow", "Lenina 1", dayScheduleData.dayScheduleRequests,
                "+79001234589", courtsData.courtRequests);
        SportsCenter sportsCenterModel = new SportsCenter(null, "Center", "Moscow", "Lenina 1",
                new WeekSchedule(dayScheduleData.dayScheduleMap), "+79001234589", courtsData.courtModels);
        return new SportsCenterData(sportsCenterRequest, sportsCenterModel);
    }

    @Test
    public void shouldMapCreateSportsCenterRequestToModel() {
        PhotoData photoData = createPhotoData();
        TimeRangeData timeRangeData = createTimeRangeData();
        CourtsData courtsData = createCourtsData(photoData);
        DayScheduleData dayScheduleData = createDayScheduleData(timeRangeData);
        SportsCenterData sportsCenterData = createSportsCenterData(dayScheduleData, courtsData);

        SportsCenter sportsCenter = assertDoesNotThrow(
                () -> sportsCenterMapper.toModel(
                        sportsCenterData.sportsCenterRequest, photoData.preparedUploadByPhotoRequest));
        SportsCenter expectedSportsCenter = sportsCenterData.sportsCenterModel;

        assertEquals(sportsCenter, expectedSportsCenter);
    }
}
