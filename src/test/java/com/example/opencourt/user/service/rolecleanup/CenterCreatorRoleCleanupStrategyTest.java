package com.example.opencourt.user.service.rolecleanup;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.example.opencourt.cities.CityFixtures.moscowEntity;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CenterCreatorRoleCleanupStrategyTest {

    @Mock
    private SportsCenterRepository sportsCenterRepository;

    @InjectMocks
    private CenterCreatorRoleCleanupStrategy strategy;

    @Test
    public void shouldClearOwnershipOfEveryReturnedCenter() {
        Long userId = 5L;
        Set<Long> expectedAdminIds1 = Set.of(5L, 6L), expectedAdminIds2 = Set.of(5L, 7L);
        SportsCenterEntity sportsCenter1 =
                new SportsCenterEntity("Court 1", moscowEntity(), "Lenina 1", "+79991234567");
        SportsCenterEntity sportsCenter2 =
                new SportsCenterEntity("Court 2", moscowEntity(), "Lenina 2", "+79991234568");
        sportsCenter1.setOwnerId(userId);
        sportsCenter2.setOwnerId(userId);
        ReflectionTestUtils.setField(sportsCenter1, "adminIds", new HashSet<>(expectedAdminIds1));
        ReflectionTestUtils.setField(sportsCenter2, "adminIds", new HashSet<>(expectedAdminIds2));
        when(sportsCenterRepository.findAllByOwnerIdForUpdate(userId))
                .thenReturn(List.of(sportsCenter1, sportsCenter2));

        assertDoesNotThrow(() -> strategy.cleanup(userId));

        assertNull(sportsCenter1.getOwnerId());
        assertNull(sportsCenter2.getOwnerId());
        assertEquals(expectedAdminIds1, sportsCenter1.getAdminIds());
        assertEquals(expectedAdminIds2, sportsCenter2.getAdminIds());
        verify(sportsCenterRepository).findAllByOwnerIdForUpdate(userId);
    }

    @Test
    public void shouldCompleteCleanupWhenOwnedCentersAreAbsent() {
        Long userId = 5L;
        when(sportsCenterRepository.findAllByOwnerIdForUpdate(userId)).thenReturn(List.of());

        assertDoesNotThrow(() -> strategy.cleanup(userId));

        verify(sportsCenterRepository).findAllByOwnerIdForUpdate(userId);
    }
}
