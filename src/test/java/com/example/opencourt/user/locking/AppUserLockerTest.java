package com.example.opencourt.user.locking;

import com.example.opencourt.user.model.LockedPair;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AppUserLockerTest {

    @Mock
    private AppUserRepository appUserRepository;

    @InjectMocks
    private AppUserLocker appUserLocker;

    @Test
    void shouldReturnValidPairWhenIdAreEquals() {
        Long requestingUserId = 10L, targetUserId = 10L;
        AppUserEntity appUserEntity = createAppUserEntity(requestingUserId);
        when(appUserRepository.findByIdForNoKeyUpdate(requestingUserId)).thenReturn(Optional.of(appUserEntity));

        LockedPair lockedPair = assertDoesNotThrow(
                () -> appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId));

        verify(appUserRepository).findByIdForNoKeyUpdate(eq(requestingUserId));
        verifyNoMoreInteractions(appUserRepository);
        assertEquals(appUserEntity, lockedPair.requestingUser().orElseThrow());
        assertEquals(appUserEntity, lockedPair.targetUser().orElseThrow());
    }

    @Test
    void shouldLockInOrderAndReturnValidPairWhenRequestingIdIsLowerThanTargetId() {
        Long requestingUserId = 10L, targetUserId = 20L;
        AppUserEntity requestingUserEntity = createAppUserEntity(requestingUserId);
        AppUserEntity targetUserEntity = createAppUserEntity(targetUserId);
        when(appUserRepository.findByIdForNoKeyUpdate(requestingUserId)).thenReturn(Optional.of(requestingUserEntity));
        when(appUserRepository.findByIdForNoKeyUpdate(targetUserId)).thenReturn(Optional.of(targetUserEntity));

        LockedPair lockedPair = assertDoesNotThrow(
                () -> appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId));

        InOrder lockOrder = inOrder(appUserRepository);
        lockOrder.verify(appUserRepository).findByIdForNoKeyUpdate(requestingUserId);
        lockOrder.verify(appUserRepository).findByIdForNoKeyUpdate(targetUserId);
        verifyNoMoreInteractions(appUserRepository);
        assertEquals(requestingUserEntity, lockedPair.requestingUser().orElseThrow());
        assertEquals(targetUserEntity, lockedPair.targetUser().orElseThrow());
    }

    @Test
    void shouldLockInOrderAndReturnValidPairWhenTargetIdIsLowerThanRequestingId() {
        Long requestingUserId = 20L, targetUserId = 10L;
        AppUserEntity requestingUserEntity = createAppUserEntity(requestingUserId);
        AppUserEntity targetUserEntity = createAppUserEntity(targetUserId);
        when(appUserRepository.findByIdForNoKeyUpdate(requestingUserId)).thenReturn(Optional.of(requestingUserEntity));
        when(appUserRepository.findByIdForNoKeyUpdate(targetUserId)).thenReturn(Optional.of(targetUserEntity));

        LockedPair lockedPair = assertDoesNotThrow(
                () -> appUserLocker.lockPairForNoKeyUpdate(requestingUserId, targetUserId));

        InOrder lockOrder = inOrder(appUserRepository);
        lockOrder.verify(appUserRepository).findByIdForNoKeyUpdate(targetUserId);
        lockOrder.verify(appUserRepository).findByIdForNoKeyUpdate(requestingUserId);
        verifyNoMoreInteractions(appUserRepository);
        assertEquals(requestingUserEntity, lockedPair.requestingUser().orElseThrow());
        assertEquals(targetUserEntity, lockedPair.targetUser().orElseThrow());
    }

    private AppUserEntity createAppUserEntity(Long id) {
        return new AppUserEntity(id, "username" + id, "password-hash", Set.of(UserRole.USER));
    }
}
