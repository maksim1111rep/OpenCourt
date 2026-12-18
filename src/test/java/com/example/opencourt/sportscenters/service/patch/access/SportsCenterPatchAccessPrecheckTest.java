package com.example.opencourt.sportscenters.service.patch.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SportsCenterPatchAccessPrecheckTest {

    private static final Long USER_ID = 5L;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private SportsCenterPatchAccessRule firstRule;

    @Mock
    private SportsCenterPatchAccessRule secondRule;

    private AppUserEntity user;

    private SportsCenterPatchAccessPrecheck precheck;

    @BeforeEach
    void setUp() {
        user = new AppUserEntity(USER_ID, "user", "encoded-password", Set.of(UserRole.USER));
        precheck = new SportsCenterPatchAccessPrecheck(appUserRepository, sportsCenterRepository,
                List.of(firstRule, secondRule));
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    public void shouldAllowPatchWhenAnyAccessRuleAllows(boolean firstAllows, boolean secondAllows) {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenterEntity sportsCenter = new SportsCenterEntity();
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenter));
        lenient().when(firstRule.allows(user, sportsCenter)).thenReturn(firstAllows);
        lenient().when(secondRule.allows(user, sportsCenter)).thenReturn(secondAllows);

        assertDoesNotThrow(() -> precheck.check(sportsCenterId, USER_ID));

        verify(appUserRepository).findByIdForShare(USER_ID);
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
    }

    @Test
    public void shouldRejectPatchWhenNoAccessRuleAllows() {
        UUID sportsCenterId = UUID.randomUUID();
        String expectedMessage = "User is not an owner or an assigned administrator of the sports center";
        SportsCenterEntity sportsCenter = new SportsCenterEntity();
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> precheck.check(sportsCenterId, USER_ID));

        assertEquals(expectedMessage, exception.getMessage());
        verify(firstRule).allows(user, sportsCenter);
        verify(secondRule).allows(user, sportsCenter);
    }

    @Test
    public void shouldRejectPatchWhenUserDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        String expectedMessage = "User was not found";
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.empty());

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> precheck.check(sportsCenterId, USER_ID));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(USER_ID);
        verifyNoInteractions(sportsCenterRepository, firstRule, secondRule);
    }

    @Test
    public void shouldThrowNotFoundWhenSportsCenterDoesNotExist() {
        UUID sportsCenterId = UUID.randomUUID();
        String expectedMessage = "Could not find SportsCenter with id: " + sportsCenterId;
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(sportsCenterRepository.findByIdForShare(sportsCenterId)).thenReturn(Optional.empty());

        SportsCenterNotFoundException exception = assertThrows(SportsCenterNotFoundException.class,
                () -> precheck.check(sportsCenterId, USER_ID));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(USER_ID);
        verify(sportsCenterRepository).findByIdForShare(sportsCenterId);
        verifyNoInteractions(firstRule, secondRule);
    }
}
