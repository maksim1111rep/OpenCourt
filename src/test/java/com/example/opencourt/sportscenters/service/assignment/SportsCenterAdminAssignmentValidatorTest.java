package com.example.opencourt.sportscenters.service.assignment;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.service.exception.CenterOwnerAdminAssignmentException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.*;

public class SportsCenterAdminAssignmentValidatorTest {

    private final SportsCenterAdminAssignmentValidator validator = new SportsCenterAdminAssignmentValidator();

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CENTER_CREATOR", "HEAD_ADMIN"})
    public void shouldRejectAssignmentWhenAssignedUserOwnsCenter(UserRole role) {
        AppUserEntity assignedUser = new AppUserEntity(20L, "creator", "encoded-password",
                Set.of(UserRole.USER, role));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(20L);

        assertThrows(CenterOwnerAdminAssignmentException.class, () -> validator.validate(assignedUser, sportsCenter));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 30L)
    public void shouldAllowAssignmentWhenAssignedUserDoesNotOwnCenter(Long ownerId) {
        AppUserEntity assignedUser = new AppUserEntity(20L, "user", "encoded-password", Set.of(UserRole.USER));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(ownerId);

        assertDoesNotThrow(() -> validator.validate(assignedUser, sportsCenter));
    }

    @Test
    public void shouldAllowAssignmentWhenExistingAdministratorHasAdminRole() {
        AppUserEntity assignedUser = new AppUserEntity(20L, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN));
        SportsCenterEntity sportsCenter = new SportsCenterEntity("Court", moscowEntity(), "Lenina 1", "+79991234567");
        sportsCenter.setOwnerId(30L);
        sportsCenter.addAdmin(40L);
        sportsCenter.addAdmin(20L);

        assertDoesNotThrow(() -> validator.validate(assignedUser, sportsCenter));
    }
}
