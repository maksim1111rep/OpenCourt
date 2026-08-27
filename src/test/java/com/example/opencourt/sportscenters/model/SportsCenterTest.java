package com.example.opencourt.sportscenters.model;

import com.example.opencourt.sportscenters.courts.model.Court;
import com.example.opencourt.sportscenters.courts.model.CourtConfiguration;
import com.example.opencourt.sportscenters.courts.model.CourtMarking;
import com.example.opencourt.sportscenters.courts.model.CourtMaterial;
import com.example.opencourt.sportscenters.courts.model.CourtType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DayOfWeek;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class SportsCenterTest {
    private static final String VALID_PHONE = "+79991234567";

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullName() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter(null, "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, List.of()));

        assertEquals("Name of center must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\n", "\r", "\n\r\n"})
    public void shouldThrowIllegalArgumentExceptionWhenBlankName(String name) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter(name, "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, List.of()));

        assertEquals("Name of center must not be blank", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullCity() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", null, "Lenina 1", createWeekSchedule(), VALID_PHONE, List.of()));

        assertEquals("City of center must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\n", "\r", "\n\r\n"})
    public void shouldThrowIllegalArgumentExceptionWhenBlankCity(String city) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", city, "Lenina 1", createWeekSchedule(), VALID_PHONE, List.of()));

        assertEquals("City of center must not be blank", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullAddress() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", null, createWeekSchedule(), VALID_PHONE, List.of()));

        assertEquals("Address of center must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\n", "\r", "\n\r\n"})
    public void shouldThrowIllegalArgumentExceptionWhenBlankAddress(String address) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", address, createWeekSchedule(), VALID_PHONE, List.of()));

        assertEquals("Address of center must not be blank", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullWeekSchedule() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", null, VALID_PHONE, List.of()));

        assertEquals("Week schedule must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullPhone() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", createWeekSchedule(), null, List.of()));

        assertEquals("Phone must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "79991234567",
            "89991234567",
            "+7999123456",
            "+799912345678",
            "+7999 1234567",
            "+7(999)1234567",
            "+7999123456a"
    })
    public void shouldThrowIllegalArgumentExceptionWhenPhoneHasInvalidFormat(String phone) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", createWeekSchedule(), phone, List.of()));

        assertEquals("Phone must be like +7XXXXXXXXXX", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullListCourts() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, null));

        assertEquals("List must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullCourtInList() {
        List<Court> courts = new ArrayList<>();
        courts.add(null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, courts));

        assertEquals("Court in the list must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenCourtNamesAreEqual() {
        List<Court> courts = List.of(
                createCourt(UUID.randomUUID(), "Central"), createCourt(UUID.randomUUID(), "Central"));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, courts));

        assertEquals("Name of courts must be unique for sports center", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNormalizedCourtNamesAreEqual() {
        List<Court> courts = List.of(
                createCourt(UUID.randomUUID(), "Central Court"),
                createCourt(UUID.randomUUID(), "  central court  "));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> createSportsCenter("Center", "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, courts));

        assertEquals("Name of courts must be unique for sports center", exception.getMessage());
    }

    @Test
    public void shouldNotChangeCourtsWhenSourceListIsModified() {
        List<Court> courts = new ArrayList<>(
                List.of(createCourt(UUID.randomUUID(), "First"), createCourt(UUID.randomUUID(), "Second")));
        List<Court> courtsCopy = new ArrayList<>(courts);
        SportsCenter sportsCenter = createSportsCenter(
                "Center", "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, courts);

        courts.clear();

        assertEquals(courtsCopy, sportsCenter.courts());
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedListIsModified() {
        SportsCenter sportsCenter = createSportsCenter(
                "Center",
                "Moscow",
                "Lenina 1",
                createWeekSchedule(),
                VALID_PHONE,
                List.of(createCourt(UUID.randomUUID(), "First"))
        );

        assertThrows(UnsupportedOperationException.class, () -> sportsCenter.courts().clear());
    }

    @Test
    public void shouldCreateObjectWhenAllDataIsValid() {
        WeekSchedule weekSchedule = createWeekSchedule();
        List<Court> courts = List.of(
                createCourt(UUID.randomUUID(), "First"), createCourt(UUID.randomUUID(), "Second"));

        SportsCenter sportsCenter = assertDoesNotThrow(() -> createSportsCenter(
                "Center", "Moscow", "Lenina 1", weekSchedule, VALID_PHONE, courts));

        assertEquals("Center", sportsCenter.name());
        assertEquals("Moscow", sportsCenter.city());
        assertEquals("Lenina 1", sportsCenter.address());
        assertEquals(weekSchedule, sportsCenter.weekSchedule());
        assertEquals(VALID_PHONE, sportsCenter.phone());
        assertEquals(courts, sportsCenter.courts());
    }

    @Test
    public void shouldCreateObjectWhenCourtsListIsEmpty() {
        assertDoesNotThrow(() -> createSportsCenter(
                "Center", "Moscow", "Lenina 1", createWeekSchedule(), VALID_PHONE, List.of()));
    }

    private SportsCenter createSportsCenter(
            String name,
            String city,
            String address,
            WeekSchedule weekSchedule,
            String phone,
            List<Court> courts
    ) {
        return new SportsCenter(UUID.randomUUID(), name, city, address, weekSchedule, phone, courts);
    }

    private WeekSchedule createWeekSchedule() {
        Map<DayOfWeek, DaySchedule> schedule = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            schedule.put(day, new DayScheduleDayOff(UUID.randomUUID()));
        }
        return new WeekSchedule(schedule);
    }

    private Court createCourt(UUID id, String name) {
        return new Court(
                id,
                name,
                CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD,
                true,
                305,
                CourtMarking.BASKETBALL_ONLY,
                List.of()
        );
    }
}
