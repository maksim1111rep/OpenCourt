package com.example.opencourt.sportscenters.service.deletion.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class HeadAdminDeletionAccessRuleTest {

    private final HeadAdminDeletionAccessRule rule = new HeadAdminDeletionAccessRule();

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {5L, 6L})
    public void shouldAllowDeletionWhenUserHasHeadAdminRole(Long ownerId) {
        AppUserEntity user = new AppUserEntity(5L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertTrue(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldRejectDeletionWhenUserHasNoHeadAdminRole(UserRole role) {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "user", "encoded-password", Set.of(UserRole.USER));
        user.addRole(role);
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(userId);

        boolean allowed = assertDoesNotThrow(() -> rule.allows(user, sportsCenter));

        assertFalse(allowed);
    }
}
