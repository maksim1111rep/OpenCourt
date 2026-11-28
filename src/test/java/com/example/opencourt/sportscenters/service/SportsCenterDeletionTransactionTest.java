package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.CourtRepository;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SportsCenterDeletionTransactionTest {

    private static final Long USER_ID = 5L;

    @Mock
    private AppUserRepository appUserRepository;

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

    @BeforeEach
    void setUpUser() {
        AppUserEntity user = new AppUserEntity(USER_ID, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
    }

    @Test
    public void shouldSavePhotoDeletionTasksAndDeleteSportsCenterWhenTwoCourtsHavePhotos() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        UUID courtId1 = UUID.randomUUID();
        UUID courtId2 = UUID.randomUUID();
        String imageKey1 = "photo1.jpg";
        String imageKey2 = "photo2.png";
        List<String> expectedImageKeys = List.of(imageKey1, imageKey2);
        ArgumentCaptor<PendingImageDeletionEntity> pendingImageDeletionCaptor =
                ArgumentCaptor.forClass(PendingImageDeletionEntity.class);

        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(courtRepository.findIdBySportsCenterId(sportsCenterId))
                .thenReturn(List.of(courtId1, courtId2));
        when(photoRepository.findNameByCourtId(courtId1)).thenReturn(List.of(imageKey1));
        when(photoRepository.findNameByCourtId(courtId2)).thenReturn(List.of(imageKey2));

        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID);

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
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

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 5L)
    public void shouldReturnEmptyListWithoutDeletingWhenSportsCenterDoesNotExist(Long expectedVersion) {
        UUID sportsCenterId = UUID.randomUUID();
        List<String> expectedImageKeys = List.of();
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.empty());

        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID);

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verifyNoMoreInteractions(sportsCenterRepository);
        verifyNoInteractions(courtRepository, photoRepository, pendingImageDeletionRepository);
    }

    @Test
    public void shouldThrowVersionRequiredExceptionWhenSportsCenterExistsAndVersionIsMissing() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));

        SportsCenterVersionRequiredException exception = assertThrows(SportsCenterVersionRequiredException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, null, USER_ID));

        assertEquals("Sports center version is required", exception.getMessage());
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verify(sportsCenterRepository, never()).delete(any(SportsCenterEntity.class));
        verifyNoInteractions(courtRepository, photoRepository, pendingImageDeletionRepository);
    }

    @Test
    public void shouldThrowVersionConflictExceptionWhenVersionsDoNotMatch() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 1L;
        Long actualVersion = 2L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(actualVersion);

        SportsCenterVersionConflictException exception = assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        assertEquals("Sports center was changed while you were editing it", exception.getMessage());
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verify(sportsCenterRepository, never()).delete(any(SportsCenterEntity.class));
        verifyNoInteractions(courtRepository, photoRepository, pendingImageDeletionRepository);
    }

    @Test
    public void shouldNotDeleteSportsCenterWhenFindingPhotosFails() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 1L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        UUID courtId1 = UUID.randomUUID();
        UUID courtId2 = UUID.randomUUID();
        RuntimeException expectedException = new RuntimeException("Could not find photos");
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(courtRepository.findIdBySportsCenterId(sportsCenterId))
                .thenReturn(List.of(courtId1, courtId2));
        when(photoRepository.findNameByCourtId(courtId1)).thenReturn(List.of("photo.jpg"));
        when(photoRepository.findNameByCourtId(courtId2)).thenThrow(expectedException);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        assertSame(expectedException, actualException);
        verify(sportsCenterRepository, never()).delete(any(SportsCenterEntity.class));
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    public void shouldDeleteSportsCenterWithoutCreatingTasksWhenCourtsHaveNoPhotos() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 1L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        UUID courtId = UUID.randomUUID();
        List<String> expectedImageKeys = List.of();
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(courtRepository.findIdBySportsCenterId(sportsCenterId)).thenReturn(List.of(courtId));
        when(photoRepository.findNameByCourtId(courtId)).thenReturn(List.of());

        List<String> imageKeys = sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID);

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).delete(same(sportsCenterEntity));
        verifyNoInteractions(pendingImageDeletionRepository);
    }
}
