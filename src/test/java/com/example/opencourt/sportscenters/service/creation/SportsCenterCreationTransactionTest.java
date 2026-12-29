package com.example.opencourt.sportscenters.service.creation;

import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.creation.access.SportsCenterCreationAccessRule;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SportsCenterCreationTransactionTest {

    private static final Long USER_ID = 5L;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @Mock
    private SportsCenterMapper sportsCenterMapper;

    @Mock
    private SportsCenterCreationAccessRule firstRule;

    @Mock
    private SportsCenterCreationAccessRule secondRule;

    private AppUserEntity user;
    private SportsCenterCreationTransaction sportsCenterCreationTransaction;

    @BeforeEach
    void setUp() {
        user = new AppUserEntity(USER_ID, "user", "encoded-password", Set.of(UserRole.USER));
        sportsCenterCreationTransaction = new SportsCenterCreationTransaction(appUserRepository,
                sportsCenterRepository, sportsCenterMapper, List.of(firstRule, secondRule));
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    public void shouldSaveSportsCenterWhenAnyAccessRuleAllows(boolean firstAllows, boolean secondAllows) {
        SportsCenter sportsCenter = sportsCenter(null, null);
        SportsCenter expectedSportsCenter = sportsCenter(UUID.randomUUID(), 0L);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity("Center", moscowEntity(),
                "Lenina 1", "+79001234567");
        sportsCenterEntity.setOwnerId(USER_ID);
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        lenient().when(firstRule.allows(user)).thenReturn(firstAllows);
        lenient().when(secondRule.allows(user)).thenReturn(secondAllows);
        when(sportsCenterMapper.toEntity(sportsCenter)).thenReturn(sportsCenterEntity);
        when(sportsCenterMapper.toModel(sportsCenterEntity)).thenReturn(expectedSportsCenter);

        SportsCenter savedSportsCenter = assertDoesNotThrow(() -> sportsCenterCreationTransaction.create(sportsCenter));

        assertEquals(expectedSportsCenter, savedSportsCenter);
        InOrder inOrder = inOrder(appUserRepository, sportsCenterRepository);
        inOrder.verify(appUserRepository).findByIdForShare(USER_ID);
        inOrder.verify(sportsCenterRepository).save(sportsCenterEntity);
        verify(sportsCenterMapper).toEntity(sportsCenter);
        verify(sportsCenterMapper).toModel(sportsCenterEntity);
    }

    @Test
    public void shouldRejectCreationWhenNoAccessRuleAllows() {
        SportsCenter sportsCenter = sportsCenter(null, null);
        String expectedMessage = "User does not have permission to create a sports center";
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> sportsCenterCreationTransaction.create(sportsCenter));

        assertEquals(expectedMessage, exception.getMessage());
        verify(firstRule).allows(user);
        verify(secondRule).allows(user);
        verifyNoInteractions(sportsCenterMapper, sportsCenterRepository);
    }

    @Test
    public void shouldRejectCreationWhenUserDoesNotExist() {
        SportsCenter sportsCenter = sportsCenter(null, null);
        String expectedMessage = "User was not found";
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.empty());

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> sportsCenterCreationTransaction.create(sportsCenter));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(USER_ID);
        verifyNoInteractions(firstRule, secondRule, sportsCenterMapper, sportsCenterRepository);
    }

    @Test
    public void shouldPropagateFailureWhenSavingSportsCenterFails() {
        SportsCenter sportsCenter = sportsCenter(null, null);
        SportsCenterEntity sportsCenterEntity = new SportsCenterEntity("Center", moscowEntity(),
                "Lenina 1", "+79001234567");
        RuntimeException expectedException = new RuntimeException("Sports center creation failed");
        when(appUserRepository.findByIdForShare(USER_ID)).thenReturn(Optional.of(user));
        when(firstRule.allows(user)).thenReturn(true);
        when(sportsCenterMapper.toEntity(sportsCenter)).thenReturn(sportsCenterEntity);
        when(sportsCenterRepository.save(sportsCenterEntity)).thenThrow(expectedException);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> sportsCenterCreationTransaction.create(sportsCenter));

        assertSame(expectedException, exception);
        verify(sportsCenterMapper, never()).toModel(any(SportsCenterEntity.class));
    }

    private SportsCenter sportsCenter(UUID id, Long version) {
        WeekSchedule weekSchedule = new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleDayOff(null),
                DayOfWeek.TUESDAY, new DayScheduleDayOff(null),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(null),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(null),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(null),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(null),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(null)));
        return new SportsCenter(id, version, false, USER_ID, "Center", moscow(), "Lenina 1", weekSchedule,
                "+79001234567", List.of());
    }
}
