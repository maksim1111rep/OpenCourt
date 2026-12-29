package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.cities.mapper.CityMapper;
import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.persistence.CityEntity;
import com.example.opencourt.sportscenters.mapper.CourtMapper;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DaySchedule;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.DayScheduleEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static com.example.opencourt.cities.CityFixtures.saintPetersburg;
import static com.example.opencourt.cities.CityFixtures.saintPetersburgEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SportsCenterEntitySynchronizerTest {

    @Mock
    private WeekScheduleEntitySynchronizer weekScheduleEntitySynchronizer;

    @Mock
    private CourtEntitySynchronizer courtEntitySynchronizer;

    @Mock
    private CourtMapper courtMapper;

    @Mock
    private CityMapper cityMapper;

    @InjectMocks
    private SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer;

    @Test
    public void shouldUpdateAllSportsCenterFieldsAndSynchronizeUnchangedSchedule() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule unchangedSchedule = weekSchedule();
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", unchangedSchedule, List.of());
        City updatedCity = saintPetersburg();
        CityEntity updatedCityEntity = saintPetersburgEntity();
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, "Updated Center", updatedCity,
                "Nevsky 1", "+79001234568", unchangedSchedule, List.of());

        when(cityMapper.toEntity(updatedCity)).thenReturn(updatedCityEntity);

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(List.of(), imageKeysToDelete);
        assertSportsCenterFields(plannedSportsCenter, currentEntity);
        verify(cityMapper).toEntity(same(updatedCity));
        assertSame(updatedCityEntity, currentEntity.getCity());
        verify(weekScheduleEntitySynchronizer).synchronize(same(currentEntity), same(unchangedSchedule));
        verifyNoMoreInteractions(weekScheduleEntitySynchronizer);
        verifyNoInteractions(courtEntitySynchronizer, courtMapper);
    }

    @Test
    public void shouldUpdateNameAndSynchronizeBothExistingCourts() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Photo removedPhoto1 = photo(UUID.randomUUID(), "photo1.jpg", (short) 1);
        Photo removedPhoto2 = photo(UUID.randomUUID(), "photo2.png", (short) 1);
        Court currentCourt1 = court(UUID.randomUUID(), "Court 1", (short) 1, List.of(removedPhoto1));
        Court currentCourt2 = court(UUID.randomUUID(), "Court 2", (short) 2, List.of(removedPhoto2));
        Court plannedCourt1 = court(currentCourt1.id(), currentCourt1.name(), currentCourt1.position(), List.of());
        Court plannedCourt2 = court(currentCourt2.id(), currentCourt2.name(), currentCourt2.position(), List.of());
        PhotoEntity removedPhotoEntity1 = photoEntity(removedPhoto1);
        PhotoEntity removedPhotoEntity2 = photoEntity(removedPhoto2);
        CourtEntity courtEntity1 = courtEntity(currentCourt1, List.of(removedPhotoEntity1));
        CourtEntity courtEntity2 = courtEntity(currentCourt2, List.of(removedPhotoEntity2));
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(courtEntity1, courtEntity2));
        CityEntity originalCity = currentEntity.getCity();
        String expectedName = "Updated Center";
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, expectedName, moscow(),
                currentEntity.getAddress(), currentEntity.getPhone(), schedule, List.of(plannedCourt1, plannedCourt2));
        when(courtEntitySynchronizer.synchronize(same(courtEntity1), same(plannedCourt1)))
                .thenAnswer(invocation -> {
                    courtEntity1.removePhoto(removedPhotoEntity1);
                    return List.of(removedPhoto1.name());
                });
        when(courtEntitySynchronizer.synchronize(same(courtEntity2), same(plannedCourt2)))
                .thenAnswer(invocation -> {
                    courtEntity2.removePhoto(removedPhotoEntity2);
                    return List.of(removedPhoto2.name());
                });
        Set<String> expectedImageKeys = Set.of(removedPhoto1.name(), removedPhoto2.name());

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedName, currentEntity.getName());
        assertSame(originalCity, currentEntity.getCity());
        assertEquals(expectedImageKeys.size(), imageKeysToDelete.size());
        assertEquals(expectedImageKeys, new HashSet<>(imageKeysToDelete));
        assertEquals(Set.of(courtEntity1, courtEntity2), new HashSet<>(currentEntity.getCourts()));
        assertEquals(List.of(), courtEntity1.getPhotos());
        assertEquals(List.of(), courtEntity2.getPhotos());
        assertNull(removedPhotoEntity1.getCourt());
        assertNull(removedPhotoEntity2.getCourt());
        verify(weekScheduleEntitySynchronizer).synchronize(same(currentEntity), same(schedule));
        verify(courtEntitySynchronizer).synchronize(same(courtEntity1), same(plannedCourt1));
        verify(courtEntitySynchronizer).synchronize(same(courtEntity2), same(plannedCourt2));
        verifyNoMoreInteractions(weekScheduleEntitySynchronizer, courtEntitySynchronizer);
        verifyNoInteractions(courtMapper, cityMapper);
    }

    @Test
    public void shouldMapAndAddBothNewCourts() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of());
        Court plannedCourt1 = court(null, "Court 1", (short) 1, List.of());
        Court plannedCourt2 = court(null, "Court 2", (short) 2, List.of());
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, currentEntity.getName(),
                moscow(), currentEntity.getAddress(), currentEntity.getPhone(), schedule,
                List.of(plannedCourt1, plannedCourt2));
        CourtEntity mappedCourt1 = courtEntity(plannedCourt1, List.of());
        CourtEntity mappedCourt2 = courtEntity(plannedCourt2, List.of());
        when(courtMapper.toEntity(same(plannedCourt1), same(currentEntity))).thenReturn(mappedCourt1);
        when(courtMapper.toEntity(same(plannedCourt2), same(currentEntity))).thenReturn(mappedCourt2);

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(List.of(), imageKeysToDelete);
        assertEquals(Set.of(mappedCourt1, mappedCourt2), new HashSet<>(currentEntity.getCourts()));
        assertSame(currentEntity, mappedCourt1.getSportsCenter());
        assertSame(currentEntity, mappedCourt2.getSportsCenter());
        verify(weekScheduleEntitySynchronizer).synchronize(same(currentEntity), same(schedule));
        verify(courtMapper).toEntity(same(plannedCourt1), same(currentEntity));
        verify(courtMapper).toEntity(same(plannedCourt2), same(currentEntity));
        verifyNoInteractions(courtEntitySynchronizer);
        verifyNoMoreInteractions(weekScheduleEntitySynchronizer, courtMapper);
    }

    @Test
    public void shouldRemoveBothMissingCourtsAndReturnAllTheirImageKeys() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Photo photo1 = photo(UUID.randomUUID(), "photo1.jpg", (short) 1);
        Photo photo2 = photo(UUID.randomUUID(), "photo2.png", (short) 2);
        Photo photo3 = photo(UUID.randomUUID(), "photo3.webp", (short) 1);
        Court currentCourt1 = court(UUID.randomUUID(), "Court 1", (short) 1, List.of(photo1, photo2));
        Court currentCourt2 = court(UUID.randomUUID(), "Court 2", (short) 2, List.of(photo3));
        CourtEntity courtEntity1 = courtEntity(currentCourt1,
                List.of(photoEntity(photo1), photoEntity(photo2)));
        CourtEntity courtEntity2 = courtEntity(currentCourt2, List.of(photoEntity(photo3)));
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(courtEntity1, courtEntity2));
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, currentEntity.getName(),
                moscow(), currentEntity.getAddress(), currentEntity.getPhone(), schedule, List.of());
        Set<String> expectedImageKeys = Set.of(photo1.name(), photo2.name(), photo3.name());

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedImageKeys.size(), imageKeysToDelete.size());
        assertEquals(expectedImageKeys, new HashSet<>(imageKeysToDelete));
        assertEquals(List.of(), currentEntity.getCourts());
        assertNull(courtEntity1.getSportsCenter());
        assertNull(courtEntity2.getSportsCenter());
        verify(weekScheduleEntitySynchronizer).synchronize(same(currentEntity), same(schedule));
        verifyNoInteractions(courtEntitySynchronizer, courtMapper);
        verifyNoMoreInteractions(weekScheduleEntitySynchronizer);
    }

    @Test
    public void shouldApplyExistingNewAndRemovedCourtChangesTogether() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Court currentRetainedCourt = court(UUID.randomUUID(), "Court 1", (short) 1, List.of());
        Photo deletedPhoto = photo(UUID.randomUUID(), "deleted-court-photo.jpg", (short) 1);
        Court deletedCourt = court(UUID.randomUUID(), "Court 2", (short) 2, List.of(deletedPhoto));
        CourtEntity retainedCourtEntity = courtEntity(currentRetainedCourt, List.of());
        CourtEntity deletedCourtEntity = courtEntity(deletedCourt, List.of(photoEntity(deletedPhoto)));
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(retainedCourtEntity, deletedCourtEntity));
        Court plannedRetainedCourt = court(currentRetainedCourt.id(), "Updated Court", (short) 1, List.of());
        Court plannedNewCourt = court(null, "Court 3", (short) 2, List.of());
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, currentEntity.getName(),
                moscow(), currentEntity.getAddress(), currentEntity.getPhone(), schedule,
                List.of(plannedRetainedCourt, plannedNewCourt));
        CourtEntity mappedNewCourt = courtEntity(plannedNewCourt, List.of());
        String removedPhotoKey = "removed-from-retained.jpg";
        when(courtEntitySynchronizer.synchronize(same(retainedCourtEntity), same(plannedRetainedCourt)))
                .thenReturn(List.of(removedPhotoKey));
        when(courtMapper.toEntity(same(plannedNewCourt), same(currentEntity))).thenReturn(mappedNewCourt);
        Set<String> expectedImageKeys = Set.of(removedPhotoKey, deletedPhoto.name());

        List<String> imageKeysToDelete = assertDoesNotThrow(
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedImageKeys.size(), imageKeysToDelete.size());
        assertEquals(expectedImageKeys, new HashSet<>(imageKeysToDelete));
        assertEquals(Set.of(retainedCourtEntity, mappedNewCourt), new HashSet<>(currentEntity.getCourts()));
        assertSame(currentEntity, retainedCourtEntity.getSportsCenter());
        assertSame(currentEntity, mappedNewCourt.getSportsCenter());
        assertNull(deletedCourtEntity.getSportsCenter());
        verify(weekScheduleEntitySynchronizer).synchronize(same(currentEntity), same(schedule));
        verify(courtEntitySynchronizer).synchronize(same(retainedCourtEntity), same(plannedRetainedCourt));
        verify(courtMapper).toEntity(same(plannedNewCourt), same(currentEntity));
        verifyNoMoreInteractions(weekScheduleEntitySynchronizer, courtEntitySynchronizer, courtMapper);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(InvalidSportsCenterId.class)
    public void shouldThrowIllegalStateExceptionWhenPlannedSportsCenterIdIsInvalid(
            InvalidSportsCenterId invalidSportsCenterId) {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of());
        CityEntity originalCity = currentEntity.getCity();
        UUID plannedSportsCenterId = invalidSportsCenterId == InvalidSportsCenterId.NULL
                ? null : UUID.randomUUID();
        City plannedCity = new City(UUID.fromString("93b3df57-4c89-44df-ac42-96f05e9cd3b9"),
                "Казань", "Республика Татарстан", 1_308_660);
        SportsCenter plannedSportsCenter = sportsCenter(plannedSportsCenterId, "Updated Center", plannedCity,
                "Baumana 1", "+79261234567", schedule, List.of());
        String expectedMessage = "Planned sports center ID must match the current sports center ID";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedMessage, exception.getMessage());
        assertEquals("Center", currentEntity.getName());
        assertSame(originalCity, currentEntity.getCity());
        assertEquals("Lenina 1", currentEntity.getAddress());
        assertEquals("+79001234567", currentEntity.getPhone());
        verifyNoInteractions(weekScheduleEntitySynchronizer, courtEntitySynchronizer, courtMapper, cityMapper);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(InvalidCurrentCourts.class)
    public void shouldThrowIllegalStateExceptionWhenCurrentCourtIdsAreInvalid(
            InvalidCurrentCourts invalidCurrentCourts) {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Court currentCourt1 = court(UUID.randomUUID(), "Court 1", (short) 1, List.of());
        Court currentCourt2 = court(UUID.randomUUID(), "Court 2", (short) 2, List.of());
        CourtEntity courtEntity1 = courtEntity(currentCourt1, List.of());
        CourtEntity courtEntity2 = courtEntity(currentCourt2, List.of());
        if (invalidCurrentCourts == InvalidCurrentCourts.NULL_ID) {
            ReflectionTestUtils.setField(courtEntity2, "id", null);
        } else {
            ReflectionTestUtils.setField(courtEntity2, "id", courtEntity1.getId());
        }
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(courtEntity1, courtEntity2));
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, "Updated Center", moscow(),
                currentEntity.getAddress(), currentEntity.getPhone(), schedule, List.of());
        String expectedMessage = "Current sports center courts must have unique persisted IDs";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedMessage, exception.getMessage());
        assertEquals("Center", currentEntity.getName());
        assertEquals(Set.of(courtEntity1, courtEntity2), new HashSet<>(currentEntity.getCourts()));
        verifyNoInteractions(weekScheduleEntitySynchronizer, courtEntitySynchronizer, courtMapper);
    }

    @Test
    public void shouldThrowIllegalStateExceptionWhenPlannedCourtDoesNotBelongToSportsCenter() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Court currentCourt = court(UUID.randomUUID(), "Court", (short) 1, List.of());
        CourtEntity currentCourtEntity = courtEntity(currentCourt, List.of());
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(currentCourtEntity));
        Court unknownCourt = court(UUID.randomUUID(), "Court", (short) 1, List.of());
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, "Updated Center", moscow(),
                currentEntity.getAddress(), currentEntity.getPhone(), schedule, List.of(unknownCourt));
        String expectedMessage = "Planned court does not belong to the current sports center: " + unknownCourt.id();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedMessage, exception.getMessage());
        assertEquals("Center", currentEntity.getName());
        assertEquals(List.of(currentCourtEntity), currentEntity.getCourts());
        verifyNoInteractions(weekScheduleEntitySynchronizer, courtEntitySynchronizer, courtMapper);
    }

    @Test
    public void shouldThrowIllegalStateExceptionWhenPlannedCourtIdIsDuplicated() {
        UUID sportsCenterId = UUID.randomUUID();
        UUID courtId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Court currentCourt = court(courtId, "Court", (short) 1, List.of());
        CourtEntity currentCourtEntity = courtEntity(currentCourt, List.of());
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(currentCourtEntity));
        Court plannedCourt1 = court(courtId, "Court 1", (short) 1, List.of());
        Court plannedCourt2 = court(courtId, "Court 2", (short) 2, List.of());
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, "Updated Center", moscow(),
                currentEntity.getAddress(), currentEntity.getPhone(), schedule, List.of(plannedCourt1, plannedCourt2));
        String expectedMessage = "Planned sports center contains duplicate court ID: " + courtId;

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertEquals(expectedMessage, exception.getMessage());
        assertEquals("Center", currentEntity.getName());
        assertEquals(List.of(currentCourtEntity), currentEntity.getCourts());
        verifyNoInteractions(weekScheduleEntitySynchronizer, courtEntitySynchronizer, courtMapper);
    }

    @Test
    public void shouldPropagateCourtMapperException() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of());
        Court plannedCourt = court(null, "Court", (short) 1, List.of());
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, currentEntity.getName(),
                moscow(), currentEntity.getAddress(), currentEntity.getPhone(), schedule,
                List.of(plannedCourt));
        IllegalStateException expectedException = new IllegalStateException("Mapping failed");
        when(courtMapper.toEntity(same(plannedCourt), same(currentEntity))).thenThrow(expectedException);

        IllegalStateException actualException = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertSame(expectedException, actualException);
        verify(courtMapper).toEntity(same(plannedCourt), same(currentEntity));
        verifyNoMoreInteractions(courtMapper);
    }

    @Test
    public void shouldPropagateWeekScheduleSynchronizerException() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of());
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, currentEntity.getName(),
                moscow(), currentEntity.getAddress(), currentEntity.getPhone(), schedule, List.of());
        IllegalStateException expectedException = new IllegalStateException("Schedule synchronization failed");
        doThrow(expectedException).when(weekScheduleEntitySynchronizer)
                .synchronize(same(currentEntity), same(schedule));

        IllegalStateException actualException = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertSame(expectedException, actualException);
        verify(weekScheduleEntitySynchronizer).synchronize(same(currentEntity), same(schedule));
        verifyNoInteractions(courtEntitySynchronizer, courtMapper);
        verifyNoMoreInteractions(weekScheduleEntitySynchronizer);
    }

    @Test
    public void shouldPropagateCourtSynchronizerException() {
        UUID sportsCenterId = UUID.randomUUID();
        WeekSchedule schedule = weekSchedule();
        Court plannedCourt = court(UUID.randomUUID(), "Court", (short) 1, List.of());
        CourtEntity currentCourtEntity = courtEntity(plannedCourt, List.of());
        SportsCenterEntity currentEntity = sportsCenterEntity(sportsCenterId, "Center", moscowEntity(), "Lenina 1",
                "+79001234567", schedule, List.of(currentCourtEntity));
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, currentEntity.getName(),
                moscow(), currentEntity.getAddress(), currentEntity.getPhone(), schedule,
                List.of(plannedCourt));
        IllegalStateException expectedException = new IllegalStateException("Court synchronization failed");
        when(courtEntitySynchronizer.synchronize(same(currentCourtEntity), same(plannedCourt)))
                .thenThrow(expectedException);

        IllegalStateException actualException = assertThrows(IllegalStateException.class,
                () -> sportsCenterEntitySynchronizer.synchronize(currentEntity, plannedSportsCenter));

        assertSame(expectedException, actualException);
        verify(courtEntitySynchronizer).synchronize(same(currentCourtEntity), same(plannedCourt));
        verifyNoInteractions(courtMapper);
        verifyNoMoreInteractions(courtEntitySynchronizer);
    }

    private static WeekSchedule weekSchedule() {
        Map<DayOfWeek, DaySchedule> schedule = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek dayOfWeek : DayOfWeek.values()) {
            schedule.put(dayOfWeek, new DayScheduleDayOff(UUID.randomUUID()));
        }
        return new WeekSchedule(schedule);
    }

    private static SportsCenter sportsCenter(UUID id, String name, City city, String address, String phone,
                                             WeekSchedule schedule, List<Court> courts) {
        return new SportsCenter(id, 1L, false, 5L, name, city, address, schedule, phone, courts);
    }

    private static SportsCenterEntity sportsCenterEntity(UUID id, String name, CityEntity city, String address,
                                                          String phone, WeekSchedule schedule,
                                                          List<CourtEntity> courts) {
        SportsCenterEntity entity = new SportsCenterEntity(name, city, address, phone);
        ReflectionTestUtils.setField(entity, "id", id);
        for (Map.Entry<DayOfWeek, DaySchedule> entry : schedule.schedule().entrySet()) {
            DayScheduleEntity daySchedule = new DayScheduleEntity(null, entry.getKey(), entry.getValue().dayType());
            ReflectionTestUtils.setField(daySchedule, "id", entry.getValue().id());
            entity.addDaySchedule(daySchedule);
        }
        courts.forEach(entity::addCourt);
        return entity;
    }

    private static Court court(UUID id, String name, short position, List<Photo> photos) {
        return new Court(id, name, position, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD,
                true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos);
    }

    private static CourtEntity courtEntity(Court source, List<PhotoEntity> photos) {
        CourtEntity entity = new CourtEntity(null, source.name(), source.position(), source.type(),
                source.configuration(), source.material(), source.lighting(), source.height(), source.marking());
        ReflectionTestUtils.setField(entity, "id", source.id());
        photos.forEach(entity::addPhoto);
        return entity;
    }

    private static Photo photo(UUID id, String name, short position) {
        String mimeType = name.endsWith(".png") ? "image/png"
                : name.endsWith(".webp") ? "image/webp" : "image/jpeg";
        return new Photo(id, name, mimeType, 100L, position);
    }

    private static PhotoEntity photoEntity(Photo source) {
        PhotoEntity entity = new PhotoEntity(null, source.name(), source.mimeType(), source.sizeBytes(),
                source.position());
        ReflectionTestUtils.setField(entity, "id", source.id());
        return entity;
    }

    private static void assertSportsCenterFields(SportsCenter expected, SportsCenterEntity actual) {
        assertEquals(expected.id(), actual.getId());
        assertEquals(expected.name(), actual.getName());
        assertEquals(expected.address(), actual.getAddress());
        assertEquals(expected.phone(), actual.getPhone());
    }

    private enum InvalidSportsCenterId {
        NULL,
        DIFFERENT
    }

    private enum InvalidCurrentCourts {
        NULL_ID,
        DUPLICATE_ID
    }
}
