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
            photos.add(new Photo(UUID.randomUUID(), "name" + i));
        }

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> createCourt("court", photos));
        assertEquals("The number of photos should not exceed 9", exception.getMessage());
    }

    @Test
    public void shouldNotChangePhotosWhenSourceListIsModified() {
        List<Photo> photos = new ArrayList<>(List.of(
                new Photo(UUID.randomUUID(), "photo1"),
                new Photo(UUID.randomUUID(), "photo2")
        ));
        List<Photo> photosCopy = new ArrayList<>(photos);
        Court court = createCourt("court", photos);

        photos.clear();
        assertEquals(photosCopy, court.photos());
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedListIsModified() {
        Court court = createCourt("court", List.of(new Photo(UUID.randomUUID(), "photo")));
        assertThrows(UnsupportedOperationException.class, () -> court.photos().clear());
    }

    @Test
    public void shouldCreateObjectWhen1Photo() {
        List<Photo> photos = List.of(new Photo(UUID.randomUUID(), "photo"));
        Court court = assertDoesNotThrow(() -> createCourt("court", photos));
        assertEquals(photos, court.photos());
    }

    @Test
    public void shouldCreateObjectWhen9Photo() {
        List<Photo> photos = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            photos.add(new Photo(UUID.randomUUID(), "name" + i));
        }
        Court court = assertDoesNotThrow(() -> createCourt("court", photos));
        assertEquals(photos, court.photos());
    }


    @Test
    public void shouldCreateObjectWhenOptionalCharacteristicsAreNull() {
        assertDoesNotThrow(() -> new Court(
                UUID.randomUUID(),
                "court",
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
        return new Court(
                UUID.randomUUID(),
                name,
                CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD,
                true,
                305,
                CourtMarking.BASKETBALL_ONLY,
                photos
        );
    }
}
