package com.example.opencourt.user.controller.response;

import com.example.opencourt.user.model.UserRole;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AdminUserResponseTest {

    @Test
    void shouldKeepOriginalRolesWhenSourceSetIsCleared() {
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        Set<UserRole> sourceRoles = new HashSet<>(expectedRoles);
        AdminUserResponse response = assertDoesNotThrow(() -> new AdminUserResponse(1L, "user1", sourceRoles, 2L));

        sourceRoles.clear();
        Set<UserRole> actualRoles = assertDoesNotThrow(response::roles);

        assertEquals(expectedRoles, actualRoles);
    }

    @Test
    void shouldThrowUnsupportedOperationExceptionWhenReturnedRolesAreModified() {
        Set<UserRole> sourceRoles = new HashSet<>(Set.of(UserRole.USER));
        AdminUserResponse response = new AdminUserResponse(1L, "user1", sourceRoles, 2L);
        Set<UserRole> roles = assertDoesNotThrow(response::roles);

        assertThrows(UnsupportedOperationException.class, () -> roles.add(UserRole.CENTER_CREATOR));
    }
}
