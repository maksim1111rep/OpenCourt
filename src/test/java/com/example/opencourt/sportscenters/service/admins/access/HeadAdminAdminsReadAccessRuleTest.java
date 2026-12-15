package com.example.opencourt.sportscenters.service.admins.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.service.admins.query.access.HeadAdminAdminsReadAccessRule;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class HeadAdminAdminsReadAccessRuleTest {

    private final HeadAdminAdminsReadAccessRule rule = new HeadAdminAdminsReadAccessRule();

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {10L, 30L})
    public void shouldAllowReadingAdminsWhenUserHasHeadAdminRole(Long ownerId) {
        AppUserEntity requestingUser = new AppUserEntity(10L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectReadingAdminsWhenUserHasNoHeadAdminRole(UserRole role) {
        AppUserEntity requestingUser = new AppUserEntity(10L, "user", "encoded-password", Set.of(role));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(10L);
        sportsCenter.addAdmin(10L);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertFalse(allowed);
    }

    @Test
    public void shouldRejectReadingAdminsWhenUserHasNoRoles() {
        AppUserEntity requestingUser = new AppUserEntity(10L, "user", "encoded-password", Set.of());
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertFalse(allowed);
    }
}
