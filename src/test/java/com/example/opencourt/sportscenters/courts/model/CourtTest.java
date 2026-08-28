package com.example.opencourt.sportscenters.courts.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class CourtTest {
    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullName() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt(null, List.of()));

        assertEquals("Name must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "   ",
            "\n",
            "\r",
            "\n\r\n"
    })
    public void shouldThrowIllegalArgumentExceptionWhenBlankName(String name) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt(name, List.of()));
        assertEquals("Name must not be blank", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNameIsLongerThan256Characters() {
        String name = "a".repeat(257);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt(name, List.of()));

        assertEquals("Name must not be longer than 256 characters", exception.getMessage());
    }

    @Test
    public void shouldCreateCourtWhenNameHas256Characters() {
        String name = "a".repeat(256);

        assertDoesNotThrow(() -> createCourt(name, List.of()));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenPositionIsNull() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", null, 305, List.of()));

        assertEquals("Position must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 21})
    public void shouldThrowIllegalArgumentExceptionWhenPositionIsOutsideAllowedRange(int position) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", position, 305, List.of()));

        assertEquals("Position must be between 1 and 20", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 20})
    public void shouldCreateCourtWhenPositionIsOnAllowedBoundary(int position) {
        assertDoesNotThrow(() -> createCourt("court", position, 305, List.of()));
    }

    @ParameterizedTest
    @ValueSource(ints = {99, 501})
    public void shouldThrowIllegalArgumentExceptionWhenHoopHeightIsOutsideAllowedRange(int height) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", height, List.of()));

        assertEquals("Hoop height must be between 100 and 500 cm", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {100, 500})
    public void shouldCreateCourtWhenHoopHeightIsOnAllowedBoundary(int height) {
        assertDoesNotThrow(() -> createCourt("court", height, List.of()));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullListPhotos() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", null));
        assertEquals("List of photos must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullPhotoInList() {
        List<Photo> photos = new ArrayList<>();
        photos.add(null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", photos));
        assertEquals("Photo in the list must not be null", exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenMoreThan9Photos() {
        List<Photo> photos = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            photos.add(createPhoto("name" + i, i % 9 + 1));
        }

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", photos));
        assertEquals("The number of photos should not exceed 9", exception.getMessage());
    }

    @Test
    public void shouldNotChangePhotosWhenSourceListIsModified() {
        List<Photo> photos = new ArrayList<>(List.of(
                createPhoto("photo1", 1),
                createPhoto("photo2", 2)
        ));
        List<Photo> photosCopy = new ArrayList<>(photos);
        Court court = createCourt("court", photos);

        photos.clear();
        assertEquals(photosCopy, court.photos());
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedListIsModified() {
        Court court = createCourt("court", List.of(createPhoto("photo", 1)));
        assertThrows(UnsupportedOperationException.class, () -> court.photos().clear());
    }

    @Test
    public void shouldCreateObjectWhen1Photo() {
        List<Photo> photos = List.of(createPhoto("photo", 1));
        Court court = assertDoesNotThrow(() -> createCourt("court", photos));
        assertEquals(photos, court.photos());
    }

    @Test
    public void shouldCreateObjectWhen9Photo() {
        List<Photo> photos = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            photos.add(createPhoto("name" + i, i + 1));
        }
        Court court = assertDoesNotThrow(() -> createCourt("court", photos));
        assertEquals(photos, court.photos());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenPhotoPositionsAreEqual() {
        List<Photo> photos = List.of(
                createPhoto("photo1", 1),
                createPhoto("photo2", 1)
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", photos));

        assertEquals("Photo positions must be unique for court", exception.getMessage());
    }


    @Test
    public void shouldCreateObjectWhenOptionalCharacteristicsAreNull() {
        assertDoesNotThrow(() -> new Court(
                UUID.randomUUID(),
                "court",
                1,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of()
        ));
    }

    private Court createCourt(String name, List<Photo> photos) {
        return createCourt(name, 1, 305, photos);
    }

    private Court createCourt(String name, Integer height, List<Photo> photos) {
        return createCourt(name, 1, height, photos);
    }

    private Court createCourt(String name, Integer position, Integer height, List<Photo> photos) {
        return new Court(
                UUID.randomUUID(),
                name,
                position,
                CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD,
                true,
                height,
                CourtMarking.BASKETBALL_ONLY,
                photos
        );
    }

    private Photo createPhoto(String name, int position) {
        return new Photo(UUID.randomUUID(), name, "image/jpeg", 1024L, position);
    }
}
