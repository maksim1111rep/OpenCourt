package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.CreatePhotoRequest;
import com.example.opencourt.sportscenters.courts.model.*;
import com.example.opencourt.sportscenters.upload.PreparedPhotoUpload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
        byte[] bytes1 = new byte[] {1, 2, 3}, bytes2 = new byte[] {1, 2};
        Long sizeBytes1 = 3L, sizeBytes2 = 2L;
        CreatePhotoRequest photoRequest1 = new CreatePhotoRequest(tempId1, photoPosition1);
        PreparedPhotoUpload photoUpload1 = new PreparedPhotoUpload(
                tempId1, photoName1, mimeType1, sizeBytes1, bytes1);
        CreatePhotoRequest photoRequest2 = new CreatePhotoRequest(tempId2, photoPosition2);
        PreparedPhotoUpload photoUpload2 = new PreparedPhotoUpload(
                tempId2, photoName2, mimeType2, sizeBytes2, bytes2);
        List<CreatePhotoRequest> photos = List.of(photoRequest1, photoRequest2);
        Map<CreatePhotoRequest, PreparedPhotoUpload> preparedUploadByPhotoRequest = Map.of(
                photoRequest1, photoUpload1,
                photoRequest2, photoUpload2);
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

        when(photoMapper.toModel(photoRequest1, photoUpload1)).thenReturn(photo1);
        when(photoMapper.toModel(photoRequest2, photoUpload2)).thenReturn(photo2);

        CreateCourtRequest courtRequest = new CreateCourtRequest(courtName, courtPosition, courtType, courtConfiguration,
                courtMaterial, courtLighting, courtHeight, courtMarking, photos);

        Court court = assertDoesNotThrow(() -> courtMapper.toModel(courtRequest, preparedUploadByPhotoRequest));
        verify(photoMapper).toModel(photoRequest1, photoUpload1);
        verify(photoMapper).toModel(photoRequest2, photoUpload2);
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
}
