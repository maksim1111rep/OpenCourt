package com.example.opencourt.user.service;

import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class UserRoleServiceTest {

    @Mock
    private AppUserRepository appUserRepository;

    private UserRoleService userRoleService;

    @BeforeEach
    void setUp() {
        userRoleService = new UserRoleService(appUserRepository, List.of());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldAddRoleAndPreserveExistingRolesWhenRoleIsAllowed(UserRole role) {
        Long userId = 1L;
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        Set<UserRole> expectedRoles = EnumSet.of(UserRole.USER, UserRole.HEAD_ADMIN, role);
        when(appUserRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> userRoleService.addRole(userId, role));

        assertEquals(expectedRoles, user.getRoles());
    }

    @Test
    public void shouldRejectRoleWhenRoleIsHeadAdmin() {
        Long userId = 1L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", expectedRoles);
        lenient().when(appUserRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

        assertThrows(RoleNotAssignableException.class, () -> userRoleService.addRole(userId, UserRole.HEAD_ADMIN));

        assertEquals(expectedRoles, user.getRoles());
    }

    @Test
    public void shouldThrowUserNotFoundExceptionWhenUserDoesNotExist() {
        Long userId = 1L;
        when(appUserRepository.findByIdForUpdate(userId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> userRoleService.addRole(userId, UserRole.CENTER_CREATOR));
    }
}
