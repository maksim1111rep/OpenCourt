package com.example.opencourt.sportscenters.service.patch.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CenterCreatorPatchAccessRuleTest {

    private final CenterCreatorPatchAccessRule rule = new CenterCreatorPatchAccessRule();

    @Test
    public void shouldAllowPatchWhenUserOwnsCenterAndHasCreatorRole() {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "creator", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(userId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 6L)
    public void shouldRejectPatchWhenCenterCreatorDoesNotOwnCenter(Long ownerId) {
        AppUserEntity user = new AppUserEntity(5L, "creator", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);
        ReflectionTestUtils.setField(sportsCenter, "adminIds", Set.of(5L, 6L));

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "CENTER_CREATOR", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectPatchWhenOwnerHasNoCreatorRole(UserRole role) {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "user", "encoded-password", Set.of(UserRole.USER));
        user.addRole(role);
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(userId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }
}
