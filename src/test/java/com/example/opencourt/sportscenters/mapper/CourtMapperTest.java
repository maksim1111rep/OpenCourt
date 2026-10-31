package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.model.*;
import com.example.opencourt.sportscenters.persistence.CourtEntity;
import com.example.opencourt.sportscenters.persistence.PhotoEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class CourtMapperTest {
    @Mock
    private PhotoMapper photoMapper;

    @InjectMocks
    private CourtMapper courtMapper;

    @Test
    public void shouldMapCourtRequestToModelWhenAllGood() {
        UUID tempId1 = UUID.randomUUID(), tempId2 = UUID.randomUUID();
        Short photoPosition1 = 1, photoPosition2 = 2;
        String mimeType1 = "image/jpeg", mimeType2 = "image/png";
        String photoName1 = "photo_name1.jpeg", photoName2 = "photo_name.png";
        Long sizeBytes1 = 3L, sizeBytes2 = 2L;
        CreatePhotoRequest photoRequest1 = new CreatePhotoRequest(tempId1, photoPosition1);
        PreparedPhotoMetadata photoMetadata1 = new PreparedPhotoMetadata(photoName1, mimeType1, sizeBytes1);
        CreatePhotoRequest photoRequest2 = new CreatePhotoRequest(tempId2, photoPosition2);
        PreparedPhotoMetadata photoMetadata2 = new PreparedPhotoMetadata(photoName2, mimeType2, sizeBytes2);
        List<CreatePhotoRequest> photos = List.of(photoRequest1, photoRequest2);
        Map<UUID, PreparedPhotoMetadata> metadataByTempId = Map.of(
                tempId1, photoMetadata1,
                tempId2, photoMetadata2);
        Photo photo1 = new Photo(null, photoName1, mimeType1, sizeBytes1, photoPosition1);
        Photo photo2 = new Photo(null, photoName2, mimeType2, sizeBytes2, photoPosition2);
        List<Photo> photoModelList = List.of(photo1, photo2);

        String courtName = "Court";
        Short courtPosition = 1;
        CourtType courtType = CourtType.INDOOR;
        CourtConfiguration courtConfiguration = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial = CourtMaterial.WOOD;
        Boolean courtLighting = true;
        Short courtHeight = 305;
        CourtMarking courtMarking = CourtMarking.BASKETBALL_ONLY;

        when(photoMapper.toModel(photoRequest1, photoMetadata1)).thenReturn(photo1);
        when(photoMapper.toModel(photoRequest2, photoMetadata2)).thenReturn(photo2);

        CreateCourtRequest courtRequest = new CreateCourtRequest(courtName, courtPosition, courtType,
                courtConfiguration, courtMaterial, courtLighting, courtHeight, courtMarking, photos);

        Court court = assertDoesNotThrow(() -> courtMapper.toModel(courtRequest, metadataByTempId));
        verify(photoMapper).toModel(photoRequest1, photoMetadata1);
        verify(photoMapper).toModel(photoRequest2, photoMetadata2);
        verifyNoMoreInteractions(photoMapper);
        assertNull(court.id());
        assertEquals(courtName, court.name());
        assertEquals(courtPosition, court.position());
        assertEquals(courtType, court.type());
        assertEquals(courtConfiguration, court.configuration());
        assertEquals(courtMaterial, court.material());
        assertEquals(courtLighting, court.lighting());
        assertEquals(courtHeight, court.height());
        assertEquals(courtMarking, court.marking());
        assertEquals(photoModelList, court.photos());
    }

    @Test
    public void shouldThrowWhenPreparedPhotoMetadataIsMissing() {
        UUID tempId = UUID.randomUUID();
        CreatePhotoRequest photoRequest = new CreatePhotoRequest(tempId, (short) 1);
        CreateCourtRequest courtRequest = new CreateCourtRequest("Court", (short) 1, CourtType.INDOOR,
                CourtConfiguration.TWO_HOOPS, CourtMaterial.WOOD, true, (short) 305,
                CourtMarking.BASKETBALL_ONLY, List.of(photoRequest));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> courtMapper.toModel(courtRequest, Map.of()));

        assertEquals("Prepared photo metadata not found for temporary ID: " + tempId, exception.getMessage());
        verifyNoInteractions(photoMapper);
    }

    @Test
    public void shouldMapCourtToEntityWithPhotos() {
        String photoName1 = "photo1.jpg", photoName2 = "photo2.png";
        String mimeType1 = "image/jpeg", mimeType2 = "image/png";
        Long sizeBytes1 = 30L, sizeBytes2 = 40L;
        Short photoPosition1 = 1, photoPosition2 = 2;
        Photo photoModel1 = new Photo(null, photoName1, mimeType1, sizeBytes1, photoPosition1);
        Photo photoModel2 = new Photo(null, photoName2, mimeType2, sizeBytes2, photoPosition2);
        String courtName = "Central";
        Short courtPosition = 1, courtHeight = 305;
        CourtType courtType = CourtType.INDOOR;
        CourtConfiguration courtConfiguration = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial = CourtMaterial.WOOD;
        Boolean courtLighting = true;
        CourtMarking courtMarking = CourtMarking.BASKETBALL_ONLY;
        Court courtModel = new Court(null, courtName, courtPosition, courtType,
                courtConfiguration, courtMaterial, courtLighting, courtHeight,
                courtMarking, List.of(photoModel1, photoModel2));
        PhotoEntity photoEntity1 = new PhotoEntity();
        PhotoEntity photoEntity2 = new PhotoEntity();
        List<PhotoEntity> photoEntityList = List.of(photoEntity1, photoEntity2);

        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();

        when(photoMapper.toEntity(same(photoModel1), any(CourtEntity.class))).thenReturn(photoEntity1);
        when(photoMapper.toEntity(same(photoModel2), any(CourtEntity.class))).thenReturn(photoEntity2);

        CourtEntity courtEntity = assertDoesNotThrow(() -> courtMapper.toEntity(courtModel, sportsCenterEntity));

        verify(photoMapper).toEntity(same(photoModel1), same(courtEntity));
        verify(photoMapper).toEntity(same(photoModel2), same(courtEntity));
        verifyNoMoreInteractions(photoMapper);

        assertNull(courtEntity.getId());
        assertSame(sportsCenterEntity, courtEntity.getSportsCenter());
        assertEquals(courtName, courtEntity.getName());
        assertEquals(courtPosition, courtEntity.getPosition());
        assertEquals(courtType, courtEntity.getCourtType());
        assertEquals(courtConfiguration, courtEntity.getCourtConfiguration());
        assertEquals(courtMaterial, courtEntity.getCourtMaterial());
        assertEquals(courtLighting, courtEntity.getCourtLighting());
        assertEquals(courtHeight, courtEntity.getCourtHoopHeightCm());
        assertEquals(courtMarking, courtEntity.getCourtMarking());
        assertEquals(photoEntityList, courtEntity.getPhotos());
    }

    @Test
    public void shouldMapCourtEntityToModelWithPhotosAndId() {
        UUID courtId = UUID.randomUUID();
        String courtName = "Court";
        Short courtPosition = 1, courtHeight = 305;
        CourtType courtType = CourtType.INDOOR;
        CourtConfiguration courtConfiguration = CourtConfiguration.TWO_HOOPS;
        CourtMaterial courtMaterial = CourtMaterial.WOOD;
        Boolean courtLighting = true;
        CourtMarking courtMarking = CourtMarking.BASKETBALL_ONLY;
        CourtEntity courtEntity = new CourtEntity(new SportsCenterEntity(), courtName, courtPosition, courtType,
                courtConfiguration, courtMaterial, courtLighting, courtHeight, courtMarking);
        ReflectionTestUtils.setField(courtEntity, "id", courtId);
        PhotoEntity photoEntity1 = new PhotoEntity();
        PhotoEntity photoEntity2 = new PhotoEntity();
        courtEntity.addPhoto(photoEntity1);
        courtEntity.addPhoto(photoEntity2);

        Photo photoModel1 = new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 30L, (short) 1);
        Photo photoModel2 = new Photo(UUID.randomUUID(), "photo2.png", "image/png", 40L, (short) 2);
        Court expectedCourt = new Court(courtId, courtName, courtPosition, courtType, courtConfiguration,
                courtMaterial, courtLighting, courtHeight, courtMarking, List.of(photoModel1, photoModel2));
        when(photoMapper.toModel(photoEntity1)).thenReturn(photoModel1);
        when(photoMapper.toModel(photoEntity2)).thenReturn(photoModel2);

        Court actualCourt = assertDoesNotThrow(() -> courtMapper.toModel(courtEntity));

        verify(photoMapper).toModel(same(photoEntity1));
        verify(photoMapper).toModel(same(photoEntity2));
        verifyNoMoreInteractions(photoMapper);
        assertEquals(expectedCourt, actualCourt);
    }
}
