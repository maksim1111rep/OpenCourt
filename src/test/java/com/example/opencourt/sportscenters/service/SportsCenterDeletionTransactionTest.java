package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.CourtRepository;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SportsCenterDeletionTransactionTest {

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private CourtRepository courtRepository;

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    @InjectMocks
    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @Test
    public void shouldSavePhotoDeletionTasksAndDeleteSportsCenterWhenTwoCourtsHavePhotos() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        UUID courtId1 = UUID.randomUUID();
        UUID courtId2 = UUID.randomUUID();
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";
        List<String> expectedImageKeys = List.of(imageKey1, imageKey2);
        ArgumentCaptor<PendingImageDeletionEntity> pendingImageDeletionCaptor =
                ArgumentCaptor.forClass(PendingImageDeletionEntity.class);

        when(sportsCenterRepository.findLockedById(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(courtRepository.findIdBySportsCenterId(sportsCenterId))
                .thenReturn(List.of(courtId1, courtId2));
        when(photoRepository.findNameByCourtId(courtId1)).thenReturn(List.of(imageKey1));
        when(photoRepository.findNameByCourtId(courtId2)).thenReturn(List.of(imageKey2));

        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId);

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).findLockedById(sportsCenterId);
        verify(courtRepository).findIdBySportsCenterId(sportsCenterId);
        verify(photoRepository).findNameByCourtId(courtId1);
        verify(photoRepository).findNameByCourtId(courtId2);
        InOrder inOrder = inOrder(pendingImageDeletionRepository, sportsCenterRepository);
        inOrder.verify(pendingImageDeletionRepository, times(2)).save(pendingImageDeletionCaptor.capture());
        inOrder.verify(sportsCenterRepository).delete(same(sportsCenterEntity));
        List<String> savedImageKeys = pendingImageDeletionCaptor.getAllValues().stream()
                .map(PendingImageDeletionEntity::getImageKey)
                .toList();
        assertEquals(expectedImageKeys, savedImageKeys);
    }

    @Test
    public void shouldReturnEmptyListWithoutDeletingWhenSportsCenterDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        List<String> expectedImageKeys = List.of();
        when(sportsCenterRepository.findLockedById(sportsCenterId)).thenReturn(Optional.empty());

        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId);

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).findLockedById(sportsCenterId);
        verifyNoMoreInteractions(sportsCenterRepository);
        verifyNoInteractions(courtRepository, photoRepository, pendingImageDeletionRepository);
    }

    @Test
    public void shouldNotDeleteSportsCenterWhenFindingPhotosFails() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        UUID courtId1 = UUID.randomUUID();
        UUID courtId2 = UUID.randomUUID();
        RuntimeException expectedException = new RuntimeException("Could not find photos");
        when(sportsCenterRepository.findLockedById(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(courtRepository.findIdBySportsCenterId(sportsCenterId))
                .thenReturn(List.of(courtId1, courtId2));
        when(photoRepository.findNameByCourtId(courtId1)).thenReturn(List.of("photo.jpg"));
        when(photoRepository.findNameByCourtId(courtId2)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId));

        assertSame(expectedException, actualException);
        verify(sportsCenterRepository, never()).delete(any(SportsCenterEntity.class));
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldDeleteSportsCenterWithoutCreatingTasksWhenCourtsHaveNoPhotos() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        UUID courtId = UUID.randomUUID();
        List<String> expectedImageKeys = List.of();
        when(sportsCenterRepository.findLockedById(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(courtRepository.findIdBySportsCenterId(sportsCenterId)).thenReturn(List.of(courtId));
        when(photoRepository.findNameByCourtId(courtId)).thenReturn(List.of());

        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId);

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).delete(same(sportsCenterEntity));
        verifyNoInteractions(pendingImageDeletionRepository);
    }
}
