package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.*;
import com.example.opencourt.sportscenters.courts.model.*;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SportsCenterMapperTest {
    @Mock
    private DayScheduleMapper dayScheduleMapper;

    @Mock
    private CourtMapper courtMapper;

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
                        new CreateTimeRangeRequest(
                                LocalTime.of(1, 10), LocalTime.of(2, 10)))),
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
                DayOfWeek.SUNDAY, new DayScheduleOpen24Hours(null)
        );
        return new DayScheduleData(dayScheduleRequests, dayScheduleMap);
    }

    private CourtsData createCourtsData() {
        List<CreateCourtRequest> courtRequests = List.of(
                new CreateCourtRequest("Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of()),
                new CreateCourtRequest("Court 2", (short) 2, null, null, null,
                        null, (short) 295, null, List.of()));
        List<Court> courtModels = List.of(
                new Court(null, "Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, List.of()),
                new Court(null, "Court 2", (short) 2, null, null, null,
                        null, (short) 295, null, List.of()));
        return new CourtsData(courtRequests, courtModels);
    }

    @Test
    public void shouldMapCreateSportsCenterRequestToModelWhenAllGood() {
        String sportsCenterName = "Center", sportsCenterCity = "Moscow", sportsCenterAddress = "Lenina 1";
        String sportsCenterPhone = "+79001234589";
        DayScheduleData dayScheduleData = createDayScheduleData();
        List<CreateDayScheduleRequest> weekScheduleRequests = dayScheduleData.dayScheduleRequests;
        Map<DayOfWeek, DaySchedule> dayScheduleMap = dayScheduleData.dayScheduleMap;
        CourtsData courtsData = createCourtsData();
        List<CreateCourtRequest> courtRequests = courtsData.courtRequests;
        List<Court> courtModels = courtsData.courtModels;
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                sportsCenterName, sportsCenterCity, sportsCenterAddress, weekScheduleRequests, sportsCenterPhone,
                courtRequests);
        Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest = Map.of();

        for (int i = 0; i < 7; i++) {
            CreateDayScheduleRequest dayScheduleRequest = weekScheduleRequests.get(i);
            when(dayScheduleMapper.toModel(dayScheduleRequest)).thenReturn(
                    dayScheduleMap.get(dayScheduleRequest.dayOfWeek()));
        }
        when(courtMapper.toModel(courtRequests.get(0), preparedUploadByPhotoRequest)).thenReturn(courtModels.get(0));
        when(courtMapper.toModel(courtRequests.get(1), preparedUploadByPhotoRequest)).thenReturn(courtModels.get(1));

        SportsCenter sportsCenter = sportsCenterMapper.toModel(sportsCenterRequest, preparedUploadByPhotoRequest);

        for (int i = 0; i < 7; i++) {
            CreateDayScheduleRequest dayScheduleRequest = weekScheduleRequests.get(i);
            verify(dayScheduleMapper).toModel(dayScheduleRequest);
        }
        verify(courtMapper).toModel(courtRequests.get(0), preparedUploadByPhotoRequest);
        verify(courtMapper).toModel(courtRequests.get(1), preparedUploadByPhotoRequest);
        verifyNoMoreInteractions(dayScheduleMapper, courtMapper);

        assertNull(sportsCenter.id());
        assertEquals(sportsCenterName, sportsCenter.name());
        assertEquals(sportsCenterCity, sportsCenter.city());
        assertEquals(sportsCenterAddress, sportsCenter.address());
        assertEquals(dayScheduleMap, sportsCenter.weekSchedule().schedule());
        assertEquals(sportsCenterPhone, sportsCenter.phone());
        assertEquals(courtModels, sportsCenter.courts());
    }

    @Test
    public void shouldMapCreateSportsCenterToModelWithEmptyWeekSchedule() {
        String sportsCenterName = "Center", sportsCenterCity = "Moscow", sportsCenterAddress = "Lenina 1";
        String sportsCenterPhone = "+79001234589";

        CourtsData courtsData = createCourtsData();
        List<CreateCourtRequest> courtRequests = courtsData.courtRequests;
        List<Court> courtModels = courtsData.courtModels;
        CreateSportsCenterRequest sportsCenterRequest = new CreateSportsCenterRequest(
                sportsCenterName, sportsCenterCity, sportsCenterAddress, List.of(), sportsCenterPhone,
                courtRequests);
        Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest = Map.of();

        when(courtMapper.toModel(courtRequests.get(0), preparedUploadByPhotoRequest)).thenReturn(courtModels.get(0));
        when(courtMapper.toModel(courtRequests.get(1), preparedUploadByPhotoRequest)).thenReturn(courtModels.get(1));

        SportsCenter sportsCenter = sportsCenterMapper.toModel(sportsCenterRequest, preparedUploadByPhotoRequest);

        verify(courtMapper).toModel(courtRequests.get(0), preparedUploadByPhotoRequest);
        verify(courtMapper).toModel(courtRequests.get(1), preparedUploadByPhotoRequest);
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
                "Center", "Moscow", "Lenina 1", weekScheduleRequests,
                "+79001234589", List.of());
        Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest = Map.of();

        when(dayScheduleMapper.toModel(mondayRequest)).thenReturn(mondayModel);

        SportsCenter sportsCenter = sportsCenterMapper.toModel(sportsCenterRequest, preparedUploadByPhotoRequest);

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
}
