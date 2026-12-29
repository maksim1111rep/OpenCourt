package com.example.opencourt.sportscenters.service.patch.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CenterAdminPatchAccessRuleTest {

    private final CenterAdminPatchAccessRule rule = new CenterAdminPatchAccessRule();

    @Test
    public void shouldAllowPatchWhenAdminOwnsCenterWithoutAssignment() {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(userId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @CsvSource(value = {"5, NULL", "6, NULL", "5, 7", "6, 7"}, nullValues = "NULL")
    public void shouldAllowPatchWhenAdminIsAssignedToCenter(Long userId, Long ownerId) {
        AppUserEntity user = new AppUserEntity(userId, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);
        ReflectionTestUtils.setField(sportsCenter, "adminIds", Set.of(5L, 6L));

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "CENTER_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectPatchWhenUserHasNoAdminRole(UserRole role) {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "user", "encoded-password", Set.of(UserRole.USER));
        user.addRole(role);
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(userId);
        ReflectionTestUtils.setField(sportsCenter, "adminIds", Set.of(5L, 6L));

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 4L)
    public void shouldRejectPatchWhenAdminNeitherOwnsCenterNorIsAssigned(Long ownerId) {
        AppUserEntity user = new AppUserEntity(6L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);
        ReflectionTestUtils.setField(sportsCenter, "adminIds", Set.of(4L, 5L));

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }

    @Test
    public void shouldRejectPatchWhenAdminDoesNotOwnCenterAndCenterHasNoAdmins() {
        AppUserEntity user = new AppUserEntity(5L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(6L);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }
}
