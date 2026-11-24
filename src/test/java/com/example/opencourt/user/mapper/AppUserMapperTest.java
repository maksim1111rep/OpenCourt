package com.example.opencourt.user.mapper;

import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.model.AppUser;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppUserMapperTest {

    private final AppUserMapper appUserMapper = new AppUserMapper();

    @Test
    public void shouldMapAppUserEntityToModel() {
        Long userId = 1L;
        String username = "user1";
        Set<UserRole> roles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        AppUserEntity entity = new AppUserEntity(userId, username, "encoded-password", roles);
        AppUser expectedUser = new AppUser(userId, username, roles);

        AppUser result = assertDoesNotThrow(() -> appUserMapper.toModel(entity));

        assertEquals(expectedUser, result);
    }
}
