package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.sportscenters.controller.request.create.*;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SportsCenterMapperTest {
    @Mock
    private DayScheduleMapper dayScheduleMapper;

    @Mock
    private CourtMapper courtMapper;

    @Mock
    private CityMapper cityMapper;

    @InjectMocks
    private SportsCenterMapper sportsCenterMapper;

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

    private DayScheduleData createDayScheduleData() {
        List<CreateDayScheduleRequest> dayScheduleRequests = List.of(
                new CreateDayScheduleRequest(DayOfWeek.MONDAY, DayType.WORK_DAY, List.of(
                        new CreateTimeRangeRequest(LocalTime.of(1, 10), LocalTime.of(2, 10)))),
                new CreateDayScheduleRequest(DayOfWeek.TUESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.WEDNESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.THURSDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.FRIDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SATURDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SUNDAY, DayType.OPEN_24_HOURS, List.of()));
        Map<DayOfWeek, DaySchedule> dayScheduleMap = Map.of(
                DayOfWeek.MONDAY, new DayScheduleWorkDay(null, List.of(
                        new TimeRange(null, LocalTime.of(1, 10), LocalTime.of(2, 10)))),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleOpen24Hours(null),
                DayOfWeek.FRIDAY, new DayScheduleOpen24Hours(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleOpen24Hours(null));
        return new DayScheduleData(dayScheduleRequests, dayScheduleMap);
    }

    private CourtsData createCourtsData() {
        List<CreateCourtRequest> courtRequests = List.of(
                new CreateCourtRequest("Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of()),
                new CreateCourtRequest("Court 2", (short) 2, null, null, null, null, (short) 295, null, List.of()));
        List<Court> courtModels = List.of(
                new Court(null, "Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of()),
                new Court(null, "Court 2", (short) 2, null, null, null, null, (short) 295, null, List.of()));
        return new CourtsData(courtRequests, courtModels);
    }

    @Test
    public void shouldMapCreateSportsCenterRequestToModelWhenAllGood() {
        City sportsCenterCity = moscow();
        String sportsCenterName = "Center", sportsCenterAddress = "Lenina 1";
        String sportsCenterPhone = "+79001234589";
        DayScheduleData dayScheduleData = createDayScheduleData();
        List<CreateDayScheduleRequest> weekScheduleRequests = dayScheduleData.dayScheduleRequests;
        Map<DayOfWeek, DaySchedule> dayScheduleMap = dayScheduleData.dayScheduleMap;
        CourtsData courtsData = createCourtsData();
        List<CreateCourtRequest> courtRequests = courtsData.courtRequests;
        List<Court> courtModels = courtsData.courtModels;
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                sportsCenterName, moscowId(), sportsCenterAddress, weekScheduleRequests, sportsCenterPhone,
                courtRequests);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of();

        for (int i = 0; i < 7; i++) {
            CreateDayScheduleRequest dayScheduleRequest = weekScheduleRequests.get(i);
            when(dayScheduleMapper.toModel(dayScheduleRequest)).thenReturn(
                    dayScheduleMap.get(dayScheduleRequest.dayOfWeek()));
        }
        when(courtMapper.toModel(courtRequests.get(0), metadataByTempId)).thenReturn(courtModels.get(0));
        when(courtMapper.toModel(courtRequests.get(1), metadataByTempId)).thenReturn(courtModels.get(1));

        SportsCenter sportsCenter = assertDoesNotThrow(
                () -> sportsCenterMapper.toModel(sportsCenterRequest, sportsCenterCity, metadataByTempId, 5L));

        for (int i = 0; i < 7; i++) {
            CreateDayScheduleRequest dayScheduleRequest = weekScheduleRequests.get(i);
            verify(dayScheduleMapper).toModel(dayScheduleRequest);
        }
        verify(courtMapper).toModel(courtRequests.get(0), metadataByTempId);
        verify(courtMapper).toModel(courtRequests.get(1), metadataByTempId);
        verifyNoInteractions(cityMapper);
        verifyNoMoreInteractions(dayScheduleMapper, courtMapper);

        assertNull(sportsCenter.id());
        assertEquals(5L, sportsCenter.ownerId());
        assertEquals(sportsCenterName, sportsCenter.name());
        assertEquals(sportsCenterCity, sportsCenter.city());
        assertEquals(sportsCenterAddress, sportsCenter.address());
        assertEquals(dayScheduleMap, sportsCenter.weekSchedule().schedule());
        assertEquals(sportsCenterPhone, sportsCenter.phone());
        assertEquals(courtModels, sportsCenter.courts());
    }

    @Test
    public void shouldMapCreateSportsCenterToModelWithEmptyWeekSchedule() {
        String sportsCenterName = "Center", sportsCenterAddress = "Lenina 1";
        String sportsCenterPhone = "+79001234589";

        CourtsData courtsData = createCourtsData();
        List<CreateCourtRequest> courtRequests = courtsData.courtRequests;
        List<Court> courtModels = courtsData.courtModels;
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                sportsCenterName, moscowId(), sportsCenterAddress, List.of(), sportsCenterPhone,
                courtRequests);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of();

        when(courtMapper.toModel(courtRequests.get(0), metadataByTempId)).thenReturn(courtModels.get(0));
        when(courtMapper.toModel(courtRequests.get(1), metadataByTempId)).thenReturn(courtModels.get(1));

        SportsCenter sportsCenter = assertDoesNotThrow(
                () -> sportsCenterMapper.toModel(sportsCenterRequest, moscow(), metadataByTempId, 5L));

        verify(courtMapper).toModel(courtRequests.get(0), metadataByTempId);
        verify(courtMapper).toModel(courtRequests.get(1), metadataByTempId);
        verifyNoInteractions(dayScheduleMapper);
        verifyNoMoreInteractions(courtMapper);

        Map<DayOfWeek, DaySchedule> weekDayScheduleMap = sportsCenter.weekSchedule().schedule();
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.MONDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.TUESDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.WEDNESDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.THURSDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.FRIDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.SATURDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.SUNDAY));
    }

    @Test
    public void shouldMapCreateSportsCenterToModelWithIncompleteWeekSchedule() {
        DayScheduleData dayScheduleData = createDayScheduleData();
        CreateDayScheduleRequest mondayRequest = dayScheduleData.dayScheduleRequests.get(0);
        DaySchedule mondayModel = dayScheduleData.dayScheduleMap.get(DayOfWeek.MONDAY);
        List<CreateDayScheduleRequest> weekScheduleRequests = List.of(mondayRequest);
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                "Center", moscowId(), "Lenina 1", weekScheduleRequests,
                "+79001234589", List.of());
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of();

        when(dayScheduleMapper.toModel(mondayRequest)).thenReturn(mondayModel);

        SportsCenter sportsCenter = assertDoesNotThrow(
                () -> sportsCenterMapper.toModel(sportsCenterRequest, moscow(), metadataByTempId, 5L));

        verify(dayScheduleMapper).toModel(mondayRequest);
        verifyNoMoreInteractions(dayScheduleMapper);
        verifyNoInteractions(courtMapper);

        Map<DayOfWeek, DaySchedule> weekDayScheduleMap = sportsCenter.weekSchedule().schedule();
        assertEquals(7, weekDayScheduleMap.size());
        assertEquals(mondayModel, weekDayScheduleMap.get(DayOfWeek.MONDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.TUESDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.WEDNESDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.THURSDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.FRIDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.SATURDAY));
        assertInstanceOf(DayScheduleDayOff.class, weekDayScheduleMap.get(DayOfWeek.SUNDAY));
    }

    @Test
    public void shouldMapSportsCenterToEntityWithDaysAndCourts() {
        Map<DayOfWeek, DaySchedule> dayScheduleModels = Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(null),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(null),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(null));
        Map<DayOfWeek, DayScheduleEntity> dayScheduleEntities = Map.of(
                DayOfWeek.MONDAY, new DayScheduleEntity(),
                DayOfWeek.TUESDAY, new DayScheduleEntity(),
                DayOfWeek.WEDNESDAY, new DayScheduleEntity(),
                DayOfWeek.THURSDAY, new DayScheduleEntity(),
                DayOfWeek.FRIDAY, new DayScheduleEntity(),
                DayOfWeek.SATURDAY, new DayScheduleEntity(),
                DayOfWeek.SUNDAY, new DayScheduleEntity());
        Court courtModel1 = new Court(null, "Court 1", (short) 1, null, null, null, null, null, null, List.of());
        Court courtModel2 = new Court(null, "Court 2", (short) 2, null, null, null, null, null, null, List.of());
        CourtEntity courtEntity1 = new CourtEntity();
        CourtEntity courtEntity2 = new CourtEntity();
        List<CourtEntity> courtEntityList = List.of(courtEntity1, courtEntity2);
        String sportsCenterName = "Center";
        City sportsCenterCity = moscow();
        CityEntity cityEntity = moscowEntity();
        String sportsCenterAddress = "Lenina 1", sportsCenterPhone = "+79001234589";
        SportsCenter sportsCenterModel = new SportsCenter(null, null, false, 5L, sportsCenterName, sportsCenterCity,
                sportsCenterAddress, new WeekSchedule(dayScheduleModels), sportsCenterPhone,
                List.of(courtModel1, courtModel2));

        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            DaySchedule dayScheduleModel = dayScheduleModels.get(dayOfWeek);
            DayScheduleEntity dayScheduleEntity = dayScheduleEntities.get(dayOfWeek);
            when(dayScheduleMapper.toEntity(same(dayOfWeek), same(dayScheduleModel),
                    any(SportsCenterEntity.class))).thenReturn(dayScheduleEntity);
        }
        when(cityMapper.toEntity(sportsCenterCity)).thenReturn(cityEntity);
        when(courtMapper.toEntity(same(courtModel1), any(SportsCenterEntity.class))).thenReturn(courtEntity1);
        when(courtMapper.toEntity(same(courtModel2), any(SportsCenterEntity.class))).thenReturn(courtEntity2);

        SportsCenterEntity sportsCenterEntity = assertDoesNotThrow(
                () -> sportsCenterMapper.toEntity(sportsCenterModel));

        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            verify(dayScheduleMapper).toEntity(same(dayOfWeek), same(dayScheduleModels.get(dayOfWeek)),
                    same(sportsCenterEntity));
        }
        verify(cityMapper).toEntity(same(sportsCenterCity));
        verify(courtMapper).toEntity(same(courtModel1), same(sportsCenterEntity));
        verify(courtMapper).toEntity(same(courtModel2), same(sportsCenterEntity));
        verifyNoMoreInteractions(dayScheduleMapper, courtMapper);

        assertNull(sportsCenterEntity.getId());
        assertEquals(5L, sportsCenterEntity.getOwnerId());
        assertEquals(sportsCenterName, sportsCenterEntity.getName());
        assertSame(cityEntity, sportsCenterEntity.getCity());
        assertEquals(sportsCenterAddress, sportsCenterEntity.getAddress());
        assertEquals(sportsCenterPhone, sportsCenterEntity.getPhone());
        assertEquals(DayOfWeek.values().length, sportsCenterEntity.getWeekSchedule().size());
        for (DayScheduleEntity dayScheduleEntity : dayScheduleEntities.values()) {
            assertTrue(sportsCenterEntity.getWeekSchedule().contains(dayScheduleEntity));
            assertSame(sportsCenterEntity, dayScheduleEntity.getSportsCenter());
        }
        assertEquals(courtEntityList, sportsCenterEntity.getCourts());
        assertSame(sportsCenterEntity, courtEntity1.getSportsCenter());
        assertSame(sportsCenterEntity, courtEntity2.getSportsCenter());
    }

    @Test
    public void shouldMapSportsCenterEntityToModelWithDaysCourtsAndId() {
        UUID sportsCenterId = UUID.randomUUID();
        Long sportsCenterVersion = 1L;
        String sportsCenterName = "Center";
        City sportsCenterCity = moscow();
        CityEntity cityEntity = moscowEntity();
        String sportsCenterAddress = "Lenina 1", sportsCenterPhone = "+79001234589";
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity(
                sportsCenterName, cityEntity, sportsCenterAddress, sportsCenterPhone);
        ReflectionTestUtils.setField(sportsCenterEntity, "id", sportsCenterId);
        ReflectionTestUtils.setField(sportsCenterEntity, "version", sportsCenterVersion);
        sportsCenterEntity.approve();
        sportsCenterEntity.setOwnerId(5L);

        Map<DayOfWeek, DayScheduleEntity> dayScheduleEntities = new HashMap<>();
        Map<DayOfWeek, DaySchedule> dayScheduleModels = new HashMap<>();
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            DayScheduleEntity dayScheduleEntity = new DayScheduleEntity(sportsCenterEntity, dayOfWeek, DayType.DAY_OFF);
            sportsCenterEntity.addDaySchedule(dayScheduleEntity);
            DaySchedule dayScheduleModel = new DayScheduleDayOff(UUID.randomUUID());
            dayScheduleEntities.put(dayOfWeek, dayScheduleEntity);
            dayScheduleModels.put(dayOfWeek, dayScheduleModel);
            when(dayScheduleMapper.toModel(dayScheduleEntity)).thenReturn(dayScheduleModel);
        }

        CourtEntity courtEntity1 = new CourtEntity();
        CourtEntity courtEntity2 = new CourtEntity();
        sportsCenterEntity.addCourt(courtEntity1);
        sportsCenterEntity.addCourt(courtEntity2);
        Court courtModel1 = new Court(UUID.randomUUID(), "Court 1", (short) 1,
                null, null, null, null, null, null, List.of());
        Court courtModel2 = new Court(UUID.randomUUID(), "Court 2", (short) 2,
                null, null, null, null, null, null, List.of());
        when(cityMapper.toModel(cityEntity)).thenReturn(sportsCenterCity);
        when(courtMapper.toModel(courtEntity1)).thenReturn(courtModel1);
        when(courtMapper.toModel(courtEntity2)).thenReturn(courtModel2);
        SportsCenter expectedSportsCenter = new SportsCenter(sportsCenterId, sportsCenterVersion, true, 5L,
                sportsCenterName, sportsCenterCity, sportsCenterAddress, new WeekSchedule(dayScheduleModels),
                sportsCenterPhone, List.of(courtModel1, courtModel2));

        SportsCenter actualSportsCenter = assertDoesNotThrow(() -> sportsCenterMapper.toModel(sportsCenterEntity));

        for (DayScheduleEntity dayScheduleEntity : dayScheduleEntities.values()) {
            verify(dayScheduleMapper).toModel(same(dayScheduleEntity));
        }
        verify(cityMapper).toModel(same(cityEntity));
        verify(courtMapper).toModel(same(courtEntity1));
        verify(courtMapper).toModel(same(courtEntity2));
        verifyNoMoreInteractions(dayScheduleMapper, courtMapper);
        assertEquals(expectedSportsCenter, actualSportsCenter);
    }
}
