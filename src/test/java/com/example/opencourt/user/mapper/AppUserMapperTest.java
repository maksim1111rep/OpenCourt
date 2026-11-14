package com.example.opencourt.user.mapper;

import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.model.AppUser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppUserMapperTest {

    private final AppUserMapper appUserMapper = new AppUserMapper();

    @Test
    public void shouldMapAppUserEntityToModel() {
        Long userId = 1L;
        String username = "user1";
        AppUserEntity entity = new AppUserEntity(userId, username, "encoded-password", UserRole.USER);
        AppUser expectedUser = new AppUser(userId, username, UserRole.USER);

        AppUser result = assertDoesNotThrow(() -> appUserMapper.toModel(entity));

        assertEquals(expectedUser, result);
    }
}
