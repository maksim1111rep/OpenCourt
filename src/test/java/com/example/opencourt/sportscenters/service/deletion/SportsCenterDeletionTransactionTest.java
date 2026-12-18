package com.example.opencourt.sportscenters.service.deletion;

import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.CourtRepository;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.PhotoRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.deletion.access.SportsCenterDeletionAccessRule;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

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

    @Mock
    private SportsCenterDeletionAccessRule firstRule;

    @Mock
    private SportsCenterDeletionAccessRule secondRule;

    private AppUserEntity user;

    private SportsCenterDeletionTransaction sportsCenterDeletionTransaction;

    @BeforeEach
    void setUp() {
        user = new AppUserEntity(USER_ID, "user", "encoded-password", Set.of(UserRole.USER));
        sportsCenterDeletionTransaction = new SportsCenterDeletionTransaction(sportsCenterRepository,
                courtRepository, photoRepository, pendingImageDeletionRepository, appUserRepository,
                List.of(firstRule, secondRule));
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    public void shouldSavePhotoDeletionTasksAndDeleteSportsCenterWhenTwoCourtsHavePhotos(
            boolean firstAllows, boolean secondAllows) {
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

        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        lenient().when(firstRule.allows(user, sportsCenterEntity)).thenReturn(firstAllows);
        lenient().when(secondRule.allows(user, sportsCenterEntity)).thenReturn(secondAllows);
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(courtRepository.findIdBySportsCenterId(sportsCenterId))
                .thenReturn(List.of(courtId1, courtId2));
        when(photoRepository.findNameByCourtId(courtId1)).thenReturn(List.of(imageKey1));
        when(photoRepository.findNameByCourtId(courtId2)).thenReturn(List.of(imageKey2));

        List<String> imageKeys = assertDoesNotThrow(
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        assertEquals(expectedImageKeys, imageKeys.stream().sorted().toList());
        InOrder lockOrder = inOrder(appUserRepository, sportsCenterRepository);
        lockOrder.verify(appUserRepository).findByIdForShare(USER_ID);
        lockOrder.verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verify(courtRepository).findIdBySportsCenterId(sportsCenterId);
        verify(photoRepository).findNameByCourtId(courtId1);
        verify(photoRepository).findNameByCourtId(courtId2);
        InOrder inOrder = inOrder(pendingImageDeletionRepository, sportsCenterRepository);
        inOrder.verify(pendingImageDeletionRepository, times(2)).save(pendingImageDeletionCaptor.capture());
        inOrder.verify(sportsCenterRepository).delete(same(sportsCenterEntity));
        List<String> savedImageKeys = pendingImageDeletionCaptor.getAllValues().stream()
                .map(PendingImageDeletionEntity::getImageKey)
                .toList();
        assertEquals(expectedImageKeys, savedImageKeys.stream().sorted().toList());
    }

    @Test
    public void shouldRejectDeletionWhenNoAccessRuleAllows() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        verify(firstRule).allows(user, sportsCenterEntity);
        verify(secondRule).allows(user, sportsCenterEntity);
        verify(sportsCenterRepository, never()).delete(any(SportsCenterEntity.class));
        verifyNoInteractions(courtRepository, photoRepository, pendingImageDeletionRepository);
    }

    @Test
    public void shouldRejectDeletionWhenUserDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        Long expectedVersion = 5L;
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class,
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        verify(appUserRepository).findByIdForShare(USER_ID);
        verifyNoInteractions(sportsCenterRepository, firstRule, secondRule, courtRepository, photoRepository,
                pendingImageDeletionRepository);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 5L)
    public void shouldReturnEmptyListWithoutDeletingWhenSportsCenterDoesNotExist(Long expectedVersion) {
        UUID sportsCenterId = UUID.randomUUID();
        List<String> expectedImageKeys = List.of();
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.empty());

        List<String> imageKeys = assertDoesNotThrow(
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verifyNoMoreInteractions(sportsCenterRepository);
        verifyNoInteractions(firstRule, secondRule, courtRepository, photoRepository, pendingImageDeletionRepository);
    }

    @Test
    public void shouldThrowVersionRequiredExceptionWhenSportsCenterExistsAndVersionIsMissing() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenterEntity = mock(SportsCenterEntity.class);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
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
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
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
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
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
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId))
                .thenReturn(Optional.of(sportsCenterEntity));
        when(sportsCenterEntity.getVersion()).thenReturn(expectedVersion);
        when(courtRepository.findIdBySportsCenterId(sportsCenterId)).thenReturn(List.of(courtId));
        when(photoRepository.findNameByCourtId(courtId)).thenReturn(List.of());

        List<String> imageKeys = assertDoesNotThrow(
                () -> sportsCenterDeletionTransaction.delete(sportsCenterId, expectedVersion, USER_ID));

        assertEquals(expectedImageKeys, imageKeys);
        verify(sportsCenterRepository).delete(same(sportsCenterEntity));
        verifyNoInteractions(pendingImageDeletionRepository);
    }
}
