package com.example.opencourt.user.service;

import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.RoleNotRevocableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import com.example.opencourt.user.service.rolecleanup.UserRoleCleanupStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class UserRoleServiceTest {

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private UserRoleCleanupStrategy centerCreatorCleanupStrategy;

    @Mock
    private UserRoleCleanupStrategy centerAdminCleanupStrategy;

    private UserRoleService userRoleService;

    @BeforeEach
    void setUp() {
        when(centerCreatorCleanupStrategy.role()).thenReturn(UserRole.CENTER_CREATOR);
        when(centerAdminCleanupStrategy.role()).thenReturn(UserRole.CENTER_ADMIN);
        userRoleService = new UserRoleService(appUserRepository,
                List.of(centerCreatorCleanupStrategy, centerAdminCleanupStrategy));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldAddRoleAndPreserveExistingRolesWhenRoleIsAllowed(UserRole role) {
        Long userId = 1L;
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        Set<UserRole> expectedRoles = EnumSet.of(UserRole.USER, UserRole.HEAD_ADMIN, role);
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> userRoleService.addRole(userId, role));

        assertEquals(expectedRoles, user.getRoles());
    }

    @Test
    public void shouldRejectRoleWhenRoleIsHeadAdmin() {
        Long userId = 1L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", expectedRoles);
        lenient().when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertThrows(RoleNotAssignableException.class, () -> userRoleService.addRole(userId, UserRole.HEAD_ADMIN));

        assertEquals(expectedRoles, user.getRoles());
    }

    @Test
    public void shouldThrowUserNotFoundExceptionWhenUserDoesNotExist() {
        Long userId = 1L;
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> userRoleService.addRole(userId, UserRole.CENTER_CREATOR));
    }

    @Test
    public void shouldRemoveCreatorRoleAndPreserveOtherRoles() {
        Long userId = 1L;
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_ADMIN);
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        assertEquals(expectedRoles, user.getRoles());
        verify(centerCreatorCleanupStrategy).cleanup(userId);
        verify(centerAdminCleanupStrategy, never()).cleanup(any());
    }

    @Test
    public void shouldRemoveAdminRoleAndPreserveOtherRoles() {
        Long userId = 1L;
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR);
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));

        assertEquals(expectedRoles, user.getRoles());
        verify(centerAdminCleanupStrategy).cleanup(userId);
        verify(centerCreatorCleanupStrategy, never()).cleanup(any());
    }

    @Test
    public void shouldRunCreatorCleanupSuccessfullyWhenCreatorRoleIsAlreadyAbsent() {
        Long userId = 1L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_ADMIN);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", expectedRoles);
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        assertEquals(expectedRoles, user.getRoles());
        verify(centerCreatorCleanupStrategy).cleanup(userId);
        verify(centerAdminCleanupStrategy, never()).cleanup(any());
    }

    @Test
    public void shouldRunAdminCleanupSuccessfullyWhenAdminRoleIsAlreadyAbsent() {
        Long userId = 1L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", expectedRoles);
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));

        assertEquals(expectedRoles, user.getRoles());
        verify(centerAdminCleanupStrategy).cleanup(userId);
        verify(centerCreatorCleanupStrategy, never()).cleanup(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "HEAD_ADMIN"})
    public void shouldRejectRemovingMandatoryRole(UserRole role) {
        Long userId = 1L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", expectedRoles);
        lenient().when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertThrows(RoleNotRevocableException.class, () -> userRoleService.removeRole(userId, role));

        assertEquals(expectedRoles, user.getRoles());
        verify(centerCreatorCleanupStrategy, never()).cleanup(any());
        verify(centerAdminCleanupStrategy, never()).cleanup(any());
    }

    @Test
    public void shouldRejectRevocationWhenUserDoesNotExist() {
        Long userId = 1L;
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        verify(centerCreatorCleanupStrategy, never()).cleanup(any());
        verify(centerAdminCleanupStrategy, never()).cleanup(any());
    }

    @Test
    public void shouldPropagateCleanupFailure() {
        Long userId = 1L;
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        RuntimeException expectedException = new RuntimeException("Cleanup failed");
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));
        doThrow(expectedException).when(centerCreatorCleanupStrategy).cleanup(userId);

        RuntimeException actualException = assertThrows(RuntimeException.class,
                () -> userRoleService.removeRole(userId, UserRole.CENTER_CREATOR));

        assertSame(expectedException, actualException);
    }

    @Test
    public void shouldRejectRevocationWhenCleanupStrategyIsMissing() {
        Long userId = 1L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", expectedRoles);
        UserRoleService serviceWithoutStrategies = new UserRoleService(appUserRepository, List.of());
        when(appUserRepository.findByIdForNoKeyUpdate(userId)).thenReturn(Optional.of(user));

        assertThrows(IllegalStateException.class,
                () -> serviceWithoutStrategies.removeRole(userId, UserRole.CENTER_CREATOR));

        assertEquals(expectedRoles, user.getRoles());
    }
}
