package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.sportscenters.controller.request.create.*;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitConfig(SportsCenterMapperIntegrationTest.TestConfig.class)
public class SportsCenterMapperIntegrationTest {

    @Configuration
    @ComponentScan(basePackageClasses = {SportsCenterMapper.class, CityMapper.class})
    static final class TestConfig {}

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
            Map<UUID, PreparedPhotoMetadata> metadataByTempId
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
                DayOfWeek.SUNDAY, new DayScheduleOpen24Hours(null));
        return new DayScheduleData(dayScheduleRequests, dayScheduleMap);
    }

    private PhotoData createPhotoData() {
        UUID uuid1 = UUID.randomUUID(), uuid2 = UUID.randomUUID();
        List<CreatePhotoRequest> photoRequests = List.of(
                new CreatePhotoRequest(uuid1, (short) 1),
                new CreatePhotoRequest(uuid2, (short) 2));
        PreparedPhotoMetadata photoMetadata1 = new PreparedPhotoMetadata("photo1.jpg", "image/jpeg", 1L);
        PreparedPhotoMetadata photoMetadata2 = new PreparedPhotoMetadata("photo2.png", "image/png", 3L);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of(
                uuid1, photoMetadata1,
                uuid2, photoMetadata2);
        List<Photo> photoModels = List.of(
                new Photo(null, photoMetadata1.name(), photoMetadata1.mimeType(),
                        photoMetadata1.sizeBytes(), photoRequests.get(0).position()),
                new Photo(null, photoMetadata2.name(), photoMetadata2.mimeType(),
                        photoMetadata2.sizeBytes(), photoRequests.get(1).position()));
        return new PhotoData(photoRequests, photoModels, metadataByTempId);
    }

    private CourtsData createCourtsData(PhotoData photoData) {
        List<CreateCourtRequest> courtRequests = List.of(
                new CreateCourtRequest("Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                        photoData.photoRequests),
                new CreateCourtRequest("Court 2", (short) 2, null, null, null, null, (short) 295, null, List.of()));
        List<Court> courtModels = List.of(
                new Court(null, "Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                        photoData.photoModels),
                new Court(null, "Court 2", (short) 2, null, null, null, null, (short) 295, null, List.of()));
        return new CourtsData(courtRequests, courtModels);
    }

    private SportsCenterData createSportsCenterData(DayScheduleData dayScheduleData, CourtsData courtsData) {
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                "Center", moscowId(), "Lenina 1", dayScheduleData.dayScheduleRequests,
                "+79001234589", courtsData.courtRequests);
        SportsCenter sportsCenterModel = new SportsCenter(null, null, false, 5L, "Center", moscow(),
                "Lenina 1", new WeekSchedule(dayScheduleData.dayScheduleMap), "+79001234589",
                courtsData.courtModels);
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
                        sportsCenterData.sportsCenterRequest, moscow(), photoData.metadataByTempId, 5L));
        SportsCenter expectedSportsCenter = sportsCenterData.sportsCenterModel;

        assertEquals(sportsCenter, expectedSportsCenter);
    }

    @Test
    public void shouldMapCompleteModelToEntityGraph() {
        String sportsCenterName = "Center";
        City sportsCenterCity = moscow();
        String sportsCenterAddress = "Lenina 1", sportsCenterPhone = "+79001234589";
        DayOfWeek workDayOfWeek = DayOfWeek.MONDAY;
        DayOfWeek open24HoursDayOfWeek = DayOfWeek.TUESDAY;
        LocalTime startTime = LocalTime.of(9, 0), endTime = LocalTime.of(18, 0);
        Map<DayOfWeek, DaySchedule> dayScheduleMap = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            dayScheduleMap.put(dayOfWeek, new DayScheduleDayOff(null));
        }
        dayScheduleMap.put(workDayOfWeek, new DayScheduleWorkDay(
                null, List.of(new TimeRange(null, startTime, endTime))));
        dayScheduleMap.put(open24HoursDayOfWeek, new DayScheduleOpen24Hours(null));

        String courtName = "Central";
        Short courtPosition = 1, courtHeight = 305;
        CourtType courtType = CourtType.INDOOR;
        CourtConfiguration courtConfiguration = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial = CourtMaterial.WOOD;
        Boolean courtLighting = true;
        CourtMarking courtMarking = CourtMarking.BASKETBALL_ONLY;
        String photoName = "photo1.jpg", mimeType = "image/jpeg";
        Long sizeBytes = 30L;
        Short photoPosition = 1;
        Photo photoModel = new Photo(null, photoName, mimeType, sizeBytes, photoPosition);
        Court courtModel = new Court(null, courtName, courtPosition, courtType, courtConfiguration,
                courtMaterial, courtLighting, courtHeight, courtMarking, List.of(photoModel));
        SportsCenter sportsCenterModel = new SportsCenter(null, null, false, 5L, sportsCenterName, sportsCenterCity,
                sportsCenterAddress, new WeekSchedule(dayScheduleMap), sportsCenterPhone, List.of(courtModel));

        SportsCenterEntity sportsCenterEntity = assertDoesNotThrow(
                () -> sportsCenterMapper.toEntity(sportsCenterModel));

        assertEquals(sportsCenterName, sportsCenterEntity.getName());
        assertEquals(sportsCenterCity.id(), sportsCenterEntity.getCity().getId());
        assertEquals(sportsCenterCity.name(), sportsCenterEntity.getCity().getName());
        assertEquals(sportsCenterCity.region(), sportsCenterEntity.getCity().getRegion());
        assertEquals(sportsCenterCity.population(), sportsCenterEntity.getCity().getPopulation());
        assertEquals(sportsCenterAddress, sportsCenterEntity.getAddress());
        assertEquals(sportsCenterPhone, sportsCenterEntity.getPhone());
        assertEquals(5L, sportsCenterEntity.getOwnerId());
        assertEquals(DayOfWeek.values().length, sportsCenterEntity.getWeekSchedule().size());
        for (DayScheduleEntity dayScheduleEntity : sportsCenterEntity.getWeekSchedule()) {
            assertSame(sportsCenterEntity, dayScheduleEntity.getSportsCenter());
        }
        DayScheduleEntity workDayEntity = sportsCenterEntity.getWeekSchedule().stream()
                .filter(day -> day.getDayOfWeek() == workDayOfWeek).findFirst().orElseThrow();
        assertEquals(DayType.WORK_DAY, workDayEntity.getDayType());
        assertEquals(1, workDayEntity.getTimeRanges().size());
        TimeRangeEntity timeRangeEntity = workDayEntity.getTimeRanges().getFirst();
        assertSame(workDayEntity, timeRangeEntity.getDaySchedule());
        assertEquals(startTime, timeRangeEntity.getStartTime());
        assertEquals(endTime, timeRangeEntity.getEndTime());

        DayScheduleEntity open24HoursEntity = sportsCenterEntity.getWeekSchedule().stream()
                .filter(day -> day.getDayOfWeek() == open24HoursDayOfWeek).findFirst().orElseThrow();
        assertEquals(DayType.OPEN_24_HOURS, open24HoursEntity.getDayType());
        assertTrue(open24HoursEntity.getTimeRanges().isEmpty());
        for (DayScheduleEntity dayScheduleEntity : sportsCenterEntity.getWeekSchedule()) {
            if (dayScheduleEntity != workDayEntity && dayScheduleEntity != open24HoursEntity) {
                assertEquals(DayType.DAY_OFF, dayScheduleEntity.getDayType());
                assertTrue(dayScheduleEntity.getTimeRanges().isEmpty());
            }
        }

        assertEquals(1, sportsCenterEntity.getCourts().size());
        CourtEntity courtEntity = sportsCenterEntity.getCourts().getFirst();
        assertSame(sportsCenterEntity, courtEntity.getSportsCenter());
        assertEquals(courtName, courtEntity.getName());
        assertEquals(courtPosition, courtEntity.getPosition());
        assertEquals(courtType, courtEntity.getCourtType());
        assertEquals(courtConfiguration, courtEntity.getCourtConfiguration());
        assertEquals(courtMaterial, courtEntity.getCourtMaterial());
        assertEquals(courtLighting, courtEntity.getCourtLighting());
        assertEquals(courtHeight, courtEntity.getCourtHoopHeightCm());
        assertEquals(courtMarking, courtEntity.getCourtMarking());
        assertEquals(1, courtEntity.getPhotos().size());
        PhotoEntity photoEntity = courtEntity.getPhotos().getFirst();
        assertSame(courtEntity, photoEntity.getCourt());
        assertEquals(photoName, photoEntity.getName());
        assertEquals(mimeType, photoEntity.getMimeType());
        assertEquals(sizeBytes, photoEntity.getSizeBytes());
        assertEquals(photoPosition, photoEntity.getPosition());
    }

    @Test
    public void shouldMapCompleteEntityGraphToModel() {
        UUID sportsCenterId = UUID.randomUUID();
        Long sportsCenterVersion = 1L;
        String sportsCenterName = "Center";
        String sportsCenterAddress = "Lenina 1", sportsCenterPhone = "+79001234589";
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity(
                sportsCenterName, moscowEntity(), sportsCenterAddress, sportsCenterPhone);
        ReflectionTestUtils.setField(sportsCenterEntity, "id", sportsCenterId);
        ReflectionTestUtils.setField(sportsCenterEntity, "version", sportsCenterVersion);
        sportsCenterEntity.setOwnerId(5L);

        Map<DayOfWeek, DaySchedule> dayScheduleMap = new HashMap<>();
        UUID workDayId = UUID.randomUUID(), timeRangeId = UUID.randomUUID();
        LocalTime startTime = LocalTime.of(9, 0), endTime = LocalTime.of(18, 0);
        DayScheduleEntity workDayEntity = new DayScheduleEntity(sportsCenterEntity, DayOfWeek.MONDAY, DayType.WORK_DAY);
        ReflectionTestUtils.setField(workDayEntity, "id", workDayId);
        TimeRangeEntity timeRangeEntity = new TimeRangeEntity(workDayEntity, startTime, endTime);
        ReflectionTestUtils.setField(timeRangeEntity, "id", timeRangeId);
        workDayEntity.addTimeRange(timeRangeEntity);
        sportsCenterEntity.addDaySchedule(workDayEntity);
        dayScheduleMap.put(DayOfWeek.MONDAY, new DayScheduleWorkDay(
                workDayId, List.of(new TimeRange(timeRangeId, startTime, endTime))));

        UUID open24HoursDayId = UUID.randomUUID();
        DayScheduleEntity open24HoursDayEntity = new DayScheduleEntity(
                sportsCenterEntity, DayOfWeek.TUESDAY, DayType.OPEN_24_HOURS);
        ReflectionTestUtils.setField(open24HoursDayEntity, "id", open24HoursDayId);
        sportsCenterEntity.addDaySchedule(open24HoursDayEntity);
        dayScheduleMap.put(DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(open24HoursDayId));

        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            if (dayOfWeek == DayOfWeek.MONDAY || dayOfWeek == DayOfWeek.TUESDAY) {
                continue;
            }
            UUID dayOffId = UUID.randomUUID();
            DayScheduleEntity dayOffEntity = new DayScheduleEntity(sportsCenterEntity, dayOfWeek, DayType.DAY_OFF);
            ReflectionTestUtils.setField(dayOffEntity, "id", dayOffId);
            sportsCenterEntity.addDaySchedule(dayOffEntity);
            dayScheduleMap.put(dayOfWeek, new DayScheduleDayOff(dayOffId));
        }

        UUID courtId = UUID.randomUUID(), photoId = UUID.randomUUID();
        String courtName = "Court";
        Short courtPosition = 1, courtHeight = 305;
        CourtType courtType = CourtType.INDOOR;
        CourtConfiguration courtConfiguration = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial = CourtMaterial.WOOD;
        Boolean courtLighting = true;
        CourtMarking courtMarking = CourtMarking.BASKETBALL_ONLY;
        CourtEntity courtEntity = new CourtEntity(sportsCenterEntity, courtName, courtPosition, courtType,
                courtConfiguration, courtMaterial, courtLighting, courtHeight, courtMarking);
        ReflectionTestUtils.setField(courtEntity, "id", courtId);
        sportsCenterEntity.addCourt(courtEntity);
        String photoName = "photo.jpg", mimeType = "image/jpeg";
        Long sizeBytes = 30L;
        Short photoPosition = 1;
        PhotoEntity photoEntity = new PhotoEntity(courtEntity, photoName, mimeType, sizeBytes, photoPosition);
        ReflectionTestUtils.setField(photoEntity, "id", photoId);
        courtEntity.addPhoto(photoEntity);

        Photo expectedPhoto = new Photo(photoId, photoName, mimeType, sizeBytes, photoPosition);
        Court expectedCourt = new Court(courtId, courtName, courtPosition, courtType, courtConfiguration,
                courtMaterial, courtLighting, courtHeight, courtMarking, List.of(expectedPhoto));
        SportsCenter expectedSportsCenter = new SportsCenter(sportsCenterId, sportsCenterVersion, false, 5L,
                sportsCenterName, moscow(), sportsCenterAddress, new WeekSchedule(dayScheduleMap),
                sportsCenterPhone, List.of(expectedCourt));

        SportsCenter actualSportsCenter = assertDoesNotThrow(() -> sportsCenterMapper.toModel(sportsCenterEntity));

        assertEquals(expectedSportsCenter, actualSportsCenter);
    }
}
