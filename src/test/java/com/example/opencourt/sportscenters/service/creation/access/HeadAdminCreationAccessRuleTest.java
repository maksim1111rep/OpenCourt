package com.example.opencourt.sportscenters.service.creation.access;

import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class HeadAdminCreationAccessRuleTest {

    private final HeadAdminCreationAccessRule rule = new HeadAdminCreationAccessRule();

    @Test
    public void shouldAllowCreationWhenUserHasHeadAdminRole() {
        AppUserEntity user = new AppUserEntity(5L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectCreationWhenUserHasNoHeadAdminRole(UserRole role) {
        AppUserEntity user = new AppUserEntity(5L, "user", "encoded-password", Set.of(UserRole.USER));
        user.addRole(role);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user));

        assertFalse(allowed);
    }
}
