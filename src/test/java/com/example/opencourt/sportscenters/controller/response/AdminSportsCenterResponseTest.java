package com.example.opencourt.sportscenters.controller.response;

import com.example.opencourt.cities.controller.response.CityResponse;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowResponse;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class AdminSportsCenterResponseTest {

    @Test
    public void shouldCopyAllFieldsWhenCreatedFromSportsCenter() {
        UUID sportsCenterId = UUID.randomUUID();
        Long version = 5L, ownerId = 10L;
        boolean approved = true;
        String name = "Center", address = "Lenina 1", phone = "+79001234567";
        List<TimeRange> ranges = List.of(
                new TimeRange(UUID.randomUUID(), LocalTime.of(9, 0), LocalTime.of(12, 0)),
                new TimeRange(UUID.randomUUID(), LocalTime.of(14, 0), LocalTime.of(20, 0)));
        WeekSchedule weekSchedule = new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleWorkDay(UUID.randomUUID(), ranges),
                DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(UUID.randomUUID()),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(UUID.randomUUID())));
        List<Photo> photos = List.of(
                new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 100L, (short) 1),
                new Photo(UUID.randomUUID(), "photo2.png", "image/png", 200L, (short) 2));
        List<Court> courts = List.of(
                new Court(UUID.randomUUID(), "Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos),
                new Court(UUID.randomUUID(), "Court 2", (short) 2, null, null, null,
                        false, (short) 295, null, List.of()));
        SportsCenter sportsCenter = new SportsCenter(sportsCenterId, version, approved, ownerId, name, moscow(),
                address, weekSchedule, phone, courts);
        CityResponse expectedCity = moscowResponse();
        AdminSportsCenterResponse expectedResponse = new AdminSportsCenterResponse(sportsCenterId, version, approved,
                ownerId, name, expectedCity, address, weekSchedule, phone, courts);

        AdminSportsCenterResponse result = assertDoesNotThrow(() -> new AdminSportsCenterResponse(sportsCenter));

        assertEquals(expectedResponse, result);
    }
}
