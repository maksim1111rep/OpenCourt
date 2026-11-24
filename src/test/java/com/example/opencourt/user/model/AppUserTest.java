package com.example.opencourt.user.model;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class AppUserTest {
    @Test
    public void shouldKeepRolesWhenSourceSetIsModified() {
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<UserRole> sourceRoles = new HashSet<>(expectedRoles);
        AppUser user = new AppUser(42L, "player", sourceRoles);

        sourceRoles.clear();
        Set<UserRole> actualRoles = assertDoesNotThrow(user::role);

        assertEquals(expectedRoles, actualRoles);
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedSetIsModified() {
        Set<UserRole> sourceRoles = new HashSet<>(Set.of(UserRole.USER));
        AppUser user = new AppUser(42L, "player", sourceRoles);
        Set<UserRole> roles = assertDoesNotThrow(user::role);

        assertThrows(UnsupportedOperationException.class, () -> roles.add(UserRole.CENTER_CREATOR));
    }
}
