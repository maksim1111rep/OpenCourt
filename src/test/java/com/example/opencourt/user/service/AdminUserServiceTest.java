package com.example.opencourt.user.service;

import com.example.opencourt.user.controller.response.AdminUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private AppUserRepository appUserRepository;

    @InjectMocks
    private AdminUserService adminUserService;

    @Test
    void shouldReturnAdminUserResponseWhenUserExists() {
        Long userId = 1L;
        Set<UserRole> roles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserEntity user = new AppUserEntity(userId, "user1", "encoded-password", roles);
        ReflectionTestUtils.setField(user, "version", 2L);
        AdminUserResponse expected = new AdminUserResponse(userId, "user1", roles, 2L);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));

        AdminUserResponse actual = assertDoesNotThrow(() -> adminUserService.get(userId));

        assertEquals(expected, actual);
        verify(appUserRepository).findById(userId);
    }

    @Test
    void shouldThrowUserNotFoundExceptionWhenUserDoesNotExist() {
        Long userId = 1L;
        when(appUserRepository.findById(userId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> adminUserService.get(userId));

        verify(appUserRepository).findById(userId);
    }
}
