package com.example.opencourt.auth.service;

import com.example.opencourt.user.AppUserRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AppUserDetailsServiceTest {

    @Mock
    private AppUserRepository appUserRepository;

    @InjectMocks
    private AppUserDetailsService appUserDetailsService;

    @Test
    public void shouldLoadUserDetailsWhenUsernameExists() {
        String username = "user1";
        String passwordHash = "encoded-password";
        AppUserEntity user = new AppUserEntity(1L, username, passwordHash, UserRole.CENTER_ADMIN);
        when(appUserRepository.findByUsername(username)).thenReturn(Optional.of(user));

        UserDetails userDetails = assertDoesNotThrow(() -> appUserDetailsService.loadUserByUsername(username));

        assertEquals(username, userDetails.getUsername());
        assertEquals(passwordHash, userDetails.getPassword());
        assertEquals(Set.of(new SimpleGrantedAuthority("ROLE_CENTER_ADMIN")), Set.copyOf(userDetails.getAuthorities()));
        verify(appUserRepository).findByUsername(username);
    }

    @Test
    public void shouldRejectLoadingUserDetailsWhenUsernameDoesNotExist() {
        String username = "unknown";
        when(appUserRepository.findByUsername(username)).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> appUserDetailsService.loadUserByUsername(username));

        verify(appUserRepository).findByUsername(username);
    }
}
