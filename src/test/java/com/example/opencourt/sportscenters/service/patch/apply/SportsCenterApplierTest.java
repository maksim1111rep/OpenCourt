package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.PendingImageDeletionEntity;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.PendingImageDeletionRepository;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.patch.access.SportsCenterPatchAccessRule;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SportsCenterApplierTest {

    private static final Long USER_ID = 5L;

    @Mock
    private AppUserRepository appUserRepository;

    private static final String VERSION_CONFLICT_MESSAGE = "Sports center was changed while you were editing it";

    @Mock
    private SportsCenterEntitySynchronizer sportsCenterEntitySynchronizer;

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private PendingImageDeletionRepository pendingImageDeletionRepository;

    @Mock
    private EntityManager entityManager;

    @Mock
    private SportsCenterMapper sportsCenterMapper;

    @Mock
    private Query constraintQuery;

    @Mock
    private SportsCenterPatchAccessRule firstRule;

    @Mock
    private SportsCenterPatchAccessRule secondRule;

    private AppUserEntity user;

    private SportsCenterApplier sportsCenterApplier;

    @BeforeEach
    void setUp() {
        user = new AppUserEntity(USER_ID, "user", "encoded-password", Set.of(UserRole.USER));
        sportsCenterApplier = new SportsCenterApplier(sportsCenterEntitySynchronizer, sportsCenterRepository,
                pendingImageDeletionRepository, entityManager, sportsCenterMapper, appUserRepository,
                List.of(firstRule, secondRule));
    }

    @Test
    void shouldThrowVersionConflictWhenSportsCenterDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, 1L);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.empty());

        SportsCenterVersionConflictException exception = assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertEquals(VERSION_CONFLICT_MESSAGE, exception.getMessage());
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verifyNoInteractions(firstRule, secondRule, entityManager, sportsCenterEntitySynchronizer,
                pendingImageDeletionRepository, sportsCenterMapper);
    }

    @Test
    void shouldThrowVersionConflictWhenVersionsDoNotMatch() {
        UUID sportsCenterId = UUID.randomUUID();
        long currentVersion = 2L;
        long plannedVersion = 1L;
        SportsCenterEntity sportsCenterEntity = sportsCenterEntity(sportsCenterId, currentVersion);
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, plannedVersion);
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));

        SportsCenterVersionConflictException exception = assertThrows(SportsCenterVersionConflictException.class,
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertEquals(VERSION_CONFLICT_MESSAGE, exception.getMessage());
        verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        verifyNoInteractions(entityManager, sportsCenterEntitySynchronizer, pendingImageDeletionRepository,
                sportsCenterMapper);
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    void shouldApplyPlanAndCreateDeletionTasksWhenVersionsMatch(boolean firstAllows, boolean secondAllows) {
        UUID sportsCenterId = UUID.randomUUID();
        long version = 1L;
        String imageKey1 = "photo1.jpg", imageKey2 = "photo2.png";
        List<String> synchronizedImageKeys = List.of(imageKey1, imageKey2);
        Set<String> expectedImageKeys = Set.of(imageKey1, imageKey2);
        SportsCenterEntity sportsCenterEntity = sportsCenterEntity(sportsCenterId, version);
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, version);
        SportsCenter savedSportsCenter = sportsCenter(sportsCenterId, version + 1);
        lenient().when(firstRule.allows(user, sportsCenterEntity)).thenReturn(firstAllows);
        lenient().when(secondRule.allows(user, sportsCenterEntity)).thenReturn(secondAllows);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(entityManager.createNativeQuery(anyString())).thenReturn(constraintQuery);
        when(sportsCenterEntitySynchronizer.synchronize(sportsCenterEntity, plannedSportsCenter))
                .thenReturn(synchronizedImageKeys);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(savedSportsCenter);

        SportsCenterApplyResult result = assertDoesNotThrow(
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertSame(savedSportsCenter, result.sportsCenter());
        assertEquals(expectedImageKeys.size(), result.deletedImageKeys().size());
        assertEquals(expectedImageKeys, Set.copyOf(result.deletedImageKeys()));
        InOrder applicationOrder = inOrder(appUserRepository, sportsCenterRepository, entityManager,
                constraintQuery, sportsCenterEntitySynchronizer);
        applicationOrder.verify(appUserRepository).findByIdForShare(USER_ID);
        applicationOrder.verify(sportsCenterRepository).findByIdForUpdate(sportsCenterId);
        applicationOrder.verify(entityManager)
                .lock(same(sportsCenterEntity), eq(LockModeType.PESSIMISTIC_FORCE_INCREMENT));
        applicationOrder.verify(entityManager).createNativeQuery(anyString());
        applicationOrder.verify(constraintQuery).executeUpdate();
        applicationOrder.verify(sportsCenterEntitySynchronizer)
                .synchronize(same(sportsCenterEntity), same(plannedSportsCenter));

        ArgumentCaptor<PendingImageDeletionEntity> deletionTaskCaptor =
                ArgumentCaptor.forClass(PendingImageDeletionEntity.class);
        verify(pendingImageDeletionRepository, times(2)).save(deletionTaskCaptor.capture());
        Set<String> savedImageKeys = deletionTaskCaptor.getAllValues().stream()
                .map(PendingImageDeletionEntity::getImageKey)
                .collect(Collectors.toSet());
        assertEquals(expectedImageKeys.size(), deletionTaskCaptor.getAllValues().size());
        assertEquals(expectedImageKeys, savedImageKeys);
        verify(entityManager).flush();
        verify(sportsCenterMapper).toModel(same(sportsCenterEntity));
    }

    @Test
    void shouldNotCreateDeletionTasksWhenSynchronizationReturnsNoKeys() {
        UUID sportsCenterId = UUID.randomUUID();
        long version = 1L;
        SportsCenterEntity sportsCenterEntity = sportsCenterEntity(sportsCenterId, version);
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, version);
        SportsCenter savedSportsCenter = sportsCenter(sportsCenterId, version + 1);
        List<String> expectedImageKeys = List.of();
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(entityManager.createNativeQuery(anyString())).thenReturn(constraintQuery);
        when(sportsCenterEntitySynchronizer.synchronize(sportsCenterEntity, plannedSportsCenter))
                .thenReturn(expectedImageKeys);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(savedSportsCenter);

        SportsCenterApplyResult result = assertDoesNotThrow(
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertSame(savedSportsCenter, result.sportsCenter());
        assertEquals(expectedImageKeys, result.deletedImageKeys());
        verifyNoInteractions(pendingImageDeletionRepository);
    }

    @Test
    void shouldPropagateExceptionAndNotCreateDeletionTasksWhenSynchronizationFails() {
        UUID sportsCenterId = UUID.randomUUID();
        long version = 1L;
        SportsCenterEntity sportsCenterEntity = sportsCenterEntity(sportsCenterId, version);
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, version);
        IllegalStateException expectedException = new IllegalStateException("Synchronization failed");
        when(firstRule.allows(user, sportsCenterEntity)).thenReturn(true);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));
        when(entityManager.createNativeQuery(anyString())).thenReturn(constraintQuery);
        when(sportsCenterEntitySynchronizer.synchronize(sportsCenterEntity, plannedSportsCenter))
                .thenThrow(expectedException);

        IllegalStateException actualException = assertThrows(IllegalStateException.class,
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertSame(expectedException, actualException);
        verifyNoInteractions(pendingImageDeletionRepository, sportsCenterMapper);
    }

    @Test
    void shouldRejectPatchWhenNoAccessRuleAllows() {
        UUID sportsCenterId = UUID.randomUUID();
        String expectedMessage = "User is not an owner or an assigned administrator of the sports center";
        SportsCenterEntity sportsCenterEntity = sportsCenterEntity(sportsCenterId, 1L);
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, 1L);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForUpdate(sportsCenterId)).thenReturn(Optional.of(sportsCenterEntity));

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertEquals(expectedMessage, exception.getMessage());
        verify(firstRule).allows(user, sportsCenterEntity);
        verify(secondRule).allows(user, sportsCenterEntity);
        verifyNoInteractions(entityManager, sportsCenterEntitySynchronizer, pendingImageDeletionRepository,
                sportsCenterMapper);
    }

    @Test
    void shouldRejectPatchWhenUserDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        String expectedMessage = "User was not found";
        SportsCenter plannedSportsCenter = sportsCenter(sportsCenterId, 1L);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.empty());

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> sportsCenterApplier.apply(sportsCenterId, plannedSportsCenter, USER_ID));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(USER_ID);
        verifyNoInteractions(sportsCenterRepository, firstRule, secondRule, entityManager,
                sportsCenterEntitySynchronizer, pendingImageDeletionRepository, sportsCenterMapper);
    }

    private static SportsCenterEntity sportsCenterEntity(UUID sportsCenterId, long version) {
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity();
        ReflectionTestUtils.setField(sportsCenterEntity, "id", sportsCenterId);
        ReflectionTestUtils.setField(sportsCenterEntity, "version", version);
        return sportsCenterEntity;
    }

    private static SportsCenter sportsCenter(UUID sportsCenterId, long version) {
        return new SportsCenter(sportsCenterId, version, false, 5L, "Center", moscow(), "Lenina 1", weekSchedule(),
                "+79123457890", List.of());
    }

    private static WeekSchedule weekSchedule() {
        return new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(UUID.randomUUID())));
    }
}
