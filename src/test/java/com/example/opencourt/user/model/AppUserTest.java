package com.example.opencourt.user.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class AppUserTest {
    @ParameterizedTest
    @MethodSource("validUsernames")
    public void shouldKeepUserDataWhenUsernameIsValid(String username) {
        Long expectedId = 10L;
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR);

        AppUser user = assertDoesNotThrow(() -> new AppUser(expectedId, username, expectedRoles));

        assertEquals(expectedId, user.id());
        assertEquals(username, user.username());
        assertEquals(expectedRoles, user.role());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @MethodSource("invalidUsernameLengths")
    public void shouldRejectUsernameWhenNullOrLengthIsInvalid(String username) {
        Set<UserRole> roles = Set.of(UserRole.USER);

        assertThrows(IllegalArgumentException.class, () -> new AppUser(10L, username, roles));
    }

    @ParameterizedTest
    @ValueSource(strings = {"     ", "user name", "user\tname", "user\nname", "игрок", "user\u007F"})
    public void shouldRejectUsernameWhenCharactersAreInvalid(String username) {
        Set<UserRole> roles = Set.of(UserRole.USER);

        assertThrows(IllegalArgumentException.class, () -> new AppUser(10L, username, roles));
    }

    private static Stream<String> validUsernames() {
        return Stream.of("Aa1!~", "Aa1!~" + "u".repeat(27), "Player_1-foo.bar", "User'1");
    }

    private static Stream<String> invalidUsernameLengths() {
        return Stream.of("user", "u".repeat(33));
    }

    @Test
    public void shouldKeepRolesWhenSourceSetIsModified() {
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<UserRole> sourceRoles = new HashSet<>(expectedRoles);
        AppUser user = new AppUser(1L, "user1", sourceRoles);

        sourceRoles.clear();
        Set<UserRole> actualRoles = assertDoesNotThrow(user::role);

        assertEquals(expectedRoles, actualRoles);
    }

    @Test
    public void shouldThrowUnsupportedOperationExceptionWhenReturnedSetIsModified() {
        Set<UserRole> sourceRoles = new HashSet<>(Set.of(UserRole.USER));
        AppUser user = new AppUser(10L, "user1", sourceRoles);
        Set<UserRole> roles = assertDoesNotThrow(user::role);

        assertThrows(UnsupportedOperationException.class, () -> roles.add(UserRole.CENTER_CREATOR));
    }
}
