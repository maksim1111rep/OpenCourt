package com.example.opencourt.sportscenters.service.deletion.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CenterCreatorDeletionAccessRuleTest {

    private final CenterCreatorDeletionAccessRule rule = new CenterCreatorDeletionAccessRule();

    @Test
    public void shouldAllowDeletionWhenUserOwnsCenterAndHasCreatorRole() {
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
    public void shouldRejectDeletionWhenUserDoesNotOwnCenter(Long ownerId) {
        AppUserEntity user = new AppUserEntity(5L, "creator", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "CENTER_CREATOR", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectDeletionWhenOwnerHasNoCreatorRole(UserRole role) {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "user", "encoded-password", Set.of(UserRole.USER));
        user.addRole(role);
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(userId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }
}
