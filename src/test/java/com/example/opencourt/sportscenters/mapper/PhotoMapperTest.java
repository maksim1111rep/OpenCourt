package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class PhotoMapperTest {
    private final PhotoMapper photoMapper = new PhotoMapper();

    @Test
    public void shouldMapPhotoRequestToPhotoModelWhenAllGood() {
        UUID tempId = UUID.randomUUID();
        String name = "photo_name", mimeType = "image/png";
        byte[] bytes = new byte[] {1, 2, 3};
        Long sizeBytes = 3L;
        Short position = (short) 1;
        CreatePhotoRequest photoRequest = new CreatePhotoRequest(tempId, position);
        PreparedPhotoUpload photoUpload = new PreparedPhotoUpload(tempId, name, mimeType, sizeBytes, bytes);

        Photo photo = assertDoesNotThrow(() -> photoMapper.toModel(photoRequest, photoUpload));
        assertEquals(null, photo.id());
        assertEquals(name, photo.name());
        assertEquals(mimeType, photo.mimeType());
        assertEquals(sizeBytes, photo.sizeBytes());
        assertEquals(position, photo.position());
    }

    @Test
    public void shouldMapPhotoToEntity() {
        String name = "photo.png", mimeType = "image/png";
        Long sizeBytes = 120L;
        Short position = 2;
        Photo photoModel = new Photo(null, name, mimeType, sizeBytes, position);
        CourtEntity courtEntity = new CourtEntity();

        PhotoEntity photoEntity = photoMapper.toEntity(photoModel, courtEntity);

        assertNull(photoEntity.getId());
        assertSame(courtEntity, photoEntity.getCourt());
        assertEquals(name, photoEntity.getName());
        assertEquals(mimeType, photoEntity.getMimeType());
        assertEquals(sizeBytes, photoEntity.getSizeBytes());
        assertEquals(position, photoEntity.getPosition());
    }

    @Test
    public void shouldMapPhotoEntityToModelWithId() {
        UUID photoId = UUID.randomUUID();
        String photoName = "photo.jpg", mimeType = "image/jpeg";
        Long sizeBytes = 120L;
        Short position = 2;
        PhotoEntity photoEntity = new PhotoEntity(new CourtEntity(), photoName, mimeType, sizeBytes, position);
        ReflectionTestUtils.setField(photoEntity, "id", photoId);
        Photo expectedPhoto = new Photo(photoId, photoName, mimeType, sizeBytes, position);

        Photo actualPhoto = photoMapper.toModel(photoEntity);

        assertEquals(expectedPhoto, actualPhoto);
    }
}
