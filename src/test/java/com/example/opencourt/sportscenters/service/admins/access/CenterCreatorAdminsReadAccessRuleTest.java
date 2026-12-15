package com.example.opencourt.sportscenters.service.admins.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.service.admins.query.access.CenterCreatorAdminsReadAccessRule;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class CenterCreatorAdminsReadAccessRuleTest {

    private final CenterCreatorAdminsReadAccessRule rule = new CenterCreatorAdminsReadAccessRule();

    @Test
    public void shouldAllowReadingAdminsWhenUserOwnsCenterAndHasCreatorRole() {
        AppUserEntity requestingUser = new AppUserEntity(10L, "creator", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(10L);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 30L)
    public void shouldRejectReadingAdminsWhenCenterCreatorDoesNotOwnCenter(Long ownerId) {
        AppUserEntity requestingUser = new AppUserEntity(10L, "creator", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);
        sportsCenter.addAdmin(10L);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertFalse(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "CENTER_CREATOR", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectReadingAdminsWhenOwnerHasNoCreatorRole(UserRole role) {
        AppUserEntity requestingUser = new AppUserEntity(10L, "user", "encoded-password", Set.of(role));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(10L);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertFalse(allowed);
    }

    @Test
    public void shouldRejectReadingAdminsWhenUserIsOnlyAssignedAdministrator() {
        AppUserEntity requestingUser = new AppUserEntity(10L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", "Moscow", "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(30L);
        sportsCenter.addAdmin(10L);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(requestingUser, sportsCenter));

        assertFalse(allowed);
    }
}
