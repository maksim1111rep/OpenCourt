package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.courts.model.Photo;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
