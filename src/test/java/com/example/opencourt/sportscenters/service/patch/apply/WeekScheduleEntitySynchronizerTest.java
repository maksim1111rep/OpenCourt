package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.mapper.DayScheduleMapper;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.persistence.TimeRangeEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class WeekScheduleEntitySynchronizerTest {

    private static final String INVALID_CURRENT_SCHEDULE_MESSAGE =
            "Current week schedule must contain exactly one persisted schedule for each day of week";

    @Mock
    private DayScheduleMapper dayScheduleMapper;

    @InjectMocks
    private WeekScheduleEntitySynchronizer weekScheduleEntitySynchronizer;

    @Test
    public void shouldKeepExistingDayEntitiesWhenScheduleDidNotChange() {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        Map<DayOfWeek, DayScheduleEntity> expectedSchedulesByDay = schedulesByDay(sportsCenter);

        assertDoesNotThrow(() -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, fixture.plannedSchedule()));

        assertSameSchedules(expectedSchedulesByDay, sportsCenter);
        verifyNoInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldReplaceChangedDaysAndKeepUnchangedDays() {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        Map<DayOfWeek, DayScheduleEntity> originalSchedulesByDay = schedulesByDay(sportsCenter);
        DaySchedule plannedMonday = new DayScheduleDayOff(null);
        DaySchedule plannedTuesday = new DayScheduleWorkDay(null, List.of(
                new TimeRange(null, LocalTime.of(8, 0), LocalTime.of(12, 0)),
                new TimeRange(null, LocalTime.of(14, 0), LocalTime.of(20, 0))));
        WeekSchedule plannedSchedule = fixture.plannedSchedule(Map.of(
                DayOfWeek.MONDAY, plannedMonday,
                DayOfWeek.TUESDAY, plannedTuesday));
        DayScheduleEntity mappedMonday = dayScheduleEntity(UUID.randomUUID(), DayOfWeek.MONDAY, DayType.DAY_OFF,
                List.of());
        DayScheduleEntity mappedTuesday = dayScheduleEntity(UUID.randomUUID(), DayOfWeek.TUESDAY, DayType.WORK_DAY,
                List.of(
                        timeRangeEntity(UUID.randomUUID(), LocalTime.of(8, 0), LocalTime.of(12, 0)),
                        timeRangeEntity(UUID.randomUUID(), LocalTime.of(14, 0), LocalTime.of(20, 0))));
        when(dayScheduleMapper.toEntity(eq(DayOfWeek.MONDAY), same(plannedMonday), same(sportsCenter)))
                .thenReturn(mappedMonday);
        when(dayScheduleMapper.toEntity(eq(DayOfWeek.TUESDAY), same(plannedTuesday), same(sportsCenter)))
                .thenReturn(mappedTuesday);

        assertDoesNotThrow(() -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, plannedSchedule));

        Map<DayOfWeek, DayScheduleEntity> actualSchedulesByDay = schedulesByDay(sportsCenter);
        assertSame(mappedMonday, actualSchedulesByDay.get(DayOfWeek.MONDAY));
        assertSame(mappedTuesday, actualSchedulesByDay.get(DayOfWeek.TUESDAY));
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            if (dayOfWeek != DayOfWeek.MONDAY && dayOfWeek != DayOfWeek.TUESDAY) {
                assertSame(originalSchedulesByDay.get(dayOfWeek), actualSchedulesByDay.get(dayOfWeek));
            }
        }
        assertNull(originalSchedulesByDay.get(DayOfWeek.MONDAY).getSportsCenter());
        assertNull(originalSchedulesByDay.get(DayOfWeek.TUESDAY).getSportsCenter());
        assertSame(sportsCenter, mappedMonday.getSportsCenter());
        assertSame(sportsCenter, mappedTuesday.getSportsCenter());
        verify(dayScheduleMapper).toEntity(eq(DayOfWeek.MONDAY), same(plannedMonday), same(sportsCenter));
        verify(dayScheduleMapper).toEntity(eq(DayOfWeek.TUESDAY), same(plannedTuesday), same(sportsCenter));
        verifyNoMoreInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldAcceptExistingWorkDayWhenTimeRangesHaveDifferentOrder() {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        DayScheduleWorkDay currentMonday = fixture.mondaySchedule();
        List<TimeRange> reversedRanges = new ArrayList<>(currentMonday.ranges());
        Collections.reverse(reversedRanges);
        DaySchedule plannedMonday = new DayScheduleWorkDay(currentMonday.id(), reversedRanges);
        WeekSchedule plannedSchedule = fixture.plannedSchedule(Map.of(DayOfWeek.MONDAY, plannedMonday));
        Map<DayOfWeek, DayScheduleEntity> expectedSchedulesByDay = schedulesByDay(sportsCenter);

        assertDoesNotThrow(() -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, plannedSchedule));

        assertSameSchedules(expectedSchedulesByDay, sportsCenter);
        verifyNoInteractions(dayScheduleMapper);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCurrentScheduleCases")
    public void shouldThrowIllegalStateExceptionWhenCurrentScheduleIsInvalid(
            String caseName, InvalidCurrentSchedule invalidSchedule) {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        invalidateCurrentSchedule(fixture, invalidSchedule);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, fixture.plannedSchedule()));

        assertEquals(INVALID_CURRENT_SCHEDULE_MESSAGE, exception.getMessage());
        verifyNoInteractions(dayScheduleMapper);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPlannedReferenceCases")
    public void shouldThrowIllegalStateExceptionWhenPlannedDayDoesNotBelongToCurrentDay(
            String caseName, InvalidPlannedReference invalidReference) {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        DaySchedule invalidMonday = invalidPlannedMonday(fixture, invalidReference);
        WeekSchedule plannedSchedule = fixture.plannedSchedule(Map.of(DayOfWeek.MONDAY, invalidMonday));
        String expectedMessage = "Planned day schedule does not belong to the current day: " + invalidMonday.id();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, plannedSchedule));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(dayScheduleMapper);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("existingDayScheduleChanges")
    public void shouldThrowIllegalStateExceptionWhenExistingDayScheduleChanged(
            String caseName, ExistingDayScheduleChange change) {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        DaySchedule changedMonday = changedExistingMonday(fixture, change);
        WeekSchedule plannedSchedule = fixture.plannedSchedule(Map.of(DayOfWeek.MONDAY, changedMonday));
        String expectedMessage = "Existing day schedule must not change: " + changedMonday.id();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, plannedSchedule));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldNotModifyScheduleWhenPlannedScheduleIsInvalid() {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        Map<DayOfWeek, DayScheduleEntity> expectedSchedulesByDay = schedulesByDay(sportsCenter);
        DaySchedule plannedMonday = new DayScheduleDayOff(null);
        DaySchedule invalidTuesday = new DayScheduleOpen24Hours(fixture.plannedByDay().get(DayOfWeek.WEDNESDAY).id());
        WeekSchedule plannedSchedule = fixture.plannedSchedule(Map.of(
                DayOfWeek.MONDAY, plannedMonday,
                DayOfWeek.TUESDAY, invalidTuesday));

        assertThrows(IllegalStateException.class,
                () -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, plannedSchedule));

        assertSameSchedules(expectedSchedulesByDay, sportsCenter);
        verifyNoInteractions(dayScheduleMapper);
    }

    @Test
    public void shouldPropagateMapperExceptionWithoutModifyingSchedule() {
        ScheduleFixture fixture = scheduleFixture();
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        Map<DayOfWeek, DayScheduleEntity> expectedSchedulesByDay = schedulesByDay(sportsCenter);
        DaySchedule plannedMonday = new DayScheduleDayOff(null);
        WeekSchedule plannedSchedule = fixture.plannedSchedule(Map.of(DayOfWeek.MONDAY, plannedMonday));
        IllegalStateException expectedException = new IllegalStateException("Mapping failed");
        when(dayScheduleMapper.toEntity(eq(DayOfWeek.MONDAY), same(plannedMonday), same(sportsCenter)))
                .thenThrow(expectedException);

        IllegalStateException actualException = assertThrows(IllegalStateException.class,
                () -> weekScheduleEntitySynchronizer.synchronize(sportsCenter, plannedSchedule));

        assertSame(expectedException, actualException);
        assertSameSchedules(expectedSchedulesByDay, sportsCenter);
        verify(dayScheduleMapper).toEntity(eq(DayOfWeek.MONDAY), same(plannedMonday), same(sportsCenter));
        verifyNoMoreInteractions(dayScheduleMapper);
    }

    private static Stream<Arguments> invalidCurrentScheduleCases() {
        return Stream.of(
                Arguments.of("missing day", InvalidCurrentSchedule.MISSING_DAY),
                Arguments.of("duplicate day", InvalidCurrentSchedule.DUPLICATE_DAY),
                Arguments.of("null ID", InvalidCurrentSchedule.NULL_ID),
                Arguments.of("duplicate ID", InvalidCurrentSchedule.DUPLICATE_ID));
    }

    private static Stream<Arguments> invalidPlannedReferenceCases() {
        return Stream.of(
                Arguments.of("unknown ID", InvalidPlannedReference.UNKNOWN_ID),
                Arguments.of("ID of another day", InvalidPlannedReference.ID_OF_ANOTHER_DAY));
    }

    private static Stream<Arguments> existingDayScheduleChanges() {
        return Stream.of(
                Arguments.of("day type changed", ExistingDayScheduleChange.DAY_TYPE),
                Arguments.of("time range removed", ExistingDayScheduleChange.RANGE_REMOVED),
                Arguments.of("time range added", ExistingDayScheduleChange.RANGE_ADDED),
                Arguments.of("time range ID changed", ExistingDayScheduleChange.RANGE_ID),
                Arguments.of("time range start changed", ExistingDayScheduleChange.RANGE_START),
                Arguments.of("time range end changed", ExistingDayScheduleChange.RANGE_END));
    }

    private static void invalidateCurrentSchedule(ScheduleFixture fixture, InvalidCurrentSchedule invalidSchedule) {
        SportsCenterEntity sportsCenter = fixture.sportsCenter();
        DayScheduleEntity monday = fixture.entitiesByDay().get(DayOfWeek.MONDAY);
        DayScheduleEntity tuesday = fixture.entitiesByDay().get(DayOfWeek.TUESDAY);
        switch (invalidSchedule) {
            case MISSING_DAY -> sportsCenter.removeDaySchedule(monday);
            case DUPLICATE_DAY -> sportsCenter.addDaySchedule(dayScheduleEntity(
                    UUID.randomUUID(), DayOfWeek.MONDAY, DayType.DAY_OFF, List.of()));
            case NULL_ID -> ReflectionTestUtils.setField(monday, "id", null);
            case DUPLICATE_ID -> ReflectionTestUtils.setField(tuesday, "id", monday.getId());
        }
    }

    private static DaySchedule invalidPlannedMonday(ScheduleFixture fixture,
                                                    InvalidPlannedReference invalidReference) {
        DayScheduleWorkDay currentMonday = fixture.mondaySchedule();
        return switch (invalidReference) {
            case UNKNOWN_ID -> new DayScheduleWorkDay(UUID.randomUUID(), currentMonday.ranges());
            case ID_OF_ANOTHER_DAY -> fixture.plannedByDay().get(DayOfWeek.TUESDAY);
        };
    }

    private static DaySchedule changedExistingMonday(ScheduleFixture fixture, ExistingDayScheduleChange change) {
        DayScheduleWorkDay currentMonday = fixture.mondaySchedule();
        TimeRange firstRange = currentMonday.ranges().get(0);
        TimeRange secondRange = currentMonday.ranges().get(1);
        return switch (change) {
            case DAY_TYPE -> new DayScheduleOpen24Hours(currentMonday.id());
            case RANGE_REMOVED -> new DayScheduleWorkDay(currentMonday.id(), List.of(firstRange));
            case RANGE_ADDED -> new DayScheduleWorkDay(currentMonday.id(), List.of(firstRange, secondRange,
                    new TimeRange(UUID.randomUUID(), LocalTime.of(19, 0), LocalTime.of(21, 0))));
            case RANGE_ID -> new DayScheduleWorkDay(currentMonday.id(), List.of(
                    new TimeRange(UUID.randomUUID(), firstRange.startTime(), firstRange.endTime()), secondRange));
            case RANGE_START -> new DayScheduleWorkDay(currentMonday.id(), List.of(
                    new TimeRange(firstRange.id(), LocalTime.of(8, 30), firstRange.endTime()), secondRange));
            case RANGE_END -> new DayScheduleWorkDay(currentMonday.id(), List.of(
                    new TimeRange(firstRange.id(), firstRange.startTime(), LocalTime.of(12, 30)), secondRange));
        };
    }

    private static ScheduleFixture scheduleFixture() {
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Center", moscowEntity(), "Lenina 1", "+79001234567");
        Map<DayOfWeek, DayScheduleEntity> entitiesByDay = new EnumMap<>(DayOfWeek.class);
        Map<DayOfWeek, DaySchedule> plannedByDay = new EnumMap<>(DayOfWeek.class);

        UUID mondayId = UUID.randomUUID();
        TimeRange mondayRange1 = new TimeRange(UUID.randomUUID(), LocalTime.of(9, 0), LocalTime.of(12, 0));
        TimeRange mondayRange2 = new TimeRange(UUID.randomUUID(), LocalTime.of(14, 0), LocalTime.of(18, 0));
        DayScheduleEntity mondayEntity = dayScheduleEntity(mondayId, DayOfWeek.MONDAY, DayType.WORK_DAY, List.of(
                timeRangeEntity(mondayRange1.id(), mondayRange1.startTime(), mondayRange1.endTime()),
                timeRangeEntity(mondayRange2.id(), mondayRange2.startTime(), mondayRange2.endTime())));
        entitiesByDay.put(DayOfWeek.MONDAY, mondayEntity);
        plannedByDay.put(DayOfWeek.MONDAY,
                new DayScheduleWorkDay(mondayId, List.of(mondayRange1, mondayRange2)));

        UUID tuesdayId = UUID.randomUUID();
        entitiesByDay.put(DayOfWeek.TUESDAY,
                dayScheduleEntity(tuesdayId, DayOfWeek.TUESDAY, DayType.OPEN_24_HOURS, List.of()));
        plannedByDay.put(DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(tuesdayId));

        for (DayOfWeek dayOfWeek : List.of(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)) {
            UUID dayScheduleId = UUID.randomUUID();
            entitiesByDay.put(dayOfWeek, dayScheduleEntity(dayScheduleId, dayOfWeek, DayType.DAY_OFF, List.of()));
            plannedByDay.put(dayOfWeek, new DayScheduleDayOff(dayScheduleId));
        }
        entitiesByDay.values().forEach(sportsCenter::addDaySchedule);
        return new ScheduleFixture(sportsCenter, Map.copyOf(entitiesByDay), Map.copyOf(plannedByDay));
    }

    private static DayScheduleEntity dayScheduleEntity(UUID id, DayOfWeek dayOfWeek, DayType dayType,
                                                       List<TimeRangeEntity> ranges) {
        DayScheduleEntity entity = new DayScheduleEntity(null, dayOfWeek, dayType);
        ReflectionTestUtils.setField(entity, "id", id);
        ranges.forEach(entity::addTimeRange);
        return entity;
    }

    private static TimeRangeEntity timeRangeEntity(UUID id, LocalTime startTime, LocalTime endTime) {
        TimeRangeEntity entity = new TimeRangeEntity(null, startTime, endTime);
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    private static Map<DayOfWeek, DayScheduleEntity> schedulesByDay(SportsCenterEntity sportsCenter) {
        Map<DayOfWeek, DayScheduleEntity> schedulesByDay = new EnumMap<>(DayOfWeek.class);
        for (DayScheduleEntity schedule : sportsCenter.getWeekSchedule()) {
            schedulesByDay.put(schedule.getDayOfWeek(), schedule);
        }
        return schedulesByDay;
    }

    private static void assertSameSchedules(Map<DayOfWeek, DayScheduleEntity> expectedSchedulesByDay,
                                            SportsCenterEntity sportsCenter) {
        Map<DayOfWeek, DayScheduleEntity> actualSchedulesByDay = schedulesByDay(sportsCenter);
        assertEquals(expectedSchedulesByDay.size(), sportsCenter.getWeekSchedule().size());
        assertEquals(expectedSchedulesByDay.keySet(), actualSchedulesByDay.keySet());
        for (DayOfWeek dayOfWeek : expectedSchedulesByDay.keySet()) {
            DayScheduleEntity actualSchedule = actualSchedulesByDay.get(dayOfWeek);
            assertSame(expectedSchedulesByDay.get(dayOfWeek), actualSchedule);
            assertSame(sportsCenter, actualSchedule.getSportsCenter());
        }
    }

    private enum InvalidCurrentSchedule {
        MISSING_DAY,
        DUPLICATE_DAY,
        NULL_ID,
        DUPLICATE_ID
    }

    private enum InvalidPlannedReference {
        UNKNOWN_ID,
        ID_OF_ANOTHER_DAY
    }

    private enum ExistingDayScheduleChange {
        DAY_TYPE,
        RANGE_REMOVED,
        RANGE_ADDED,
        RANGE_ID,
        RANGE_START,
        RANGE_END
    }

    private record ScheduleFixture(
            SportsCenterEntity sportsCenter,
            Map<DayOfWeek, DayScheduleEntity> entitiesByDay,
            Map<DayOfWeek, DaySchedule> plannedByDay
    ) {
        private WeekSchedule plannedSchedule() {
            return new WeekSchedule(plannedByDay);
        }

        private WeekSchedule plannedSchedule(Map<DayOfWeek, DaySchedule> replacements) {
            Map<DayOfWeek, DaySchedule> schedule = new EnumMap<>(plannedByDay);
            schedule.putAll(replacements);
            return new WeekSchedule(schedule);
        }

        private DayScheduleWorkDay mondaySchedule() {
            return (DayScheduleWorkDay) plannedByDay.get(DayOfWeek.MONDAY);
        }
    }
}
