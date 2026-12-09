package com.example.opencourt.auth.service;

import com.example.opencourt.user.repository.AppUserRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
        Long userId = 1L;
        long userVersion = 3L;
        String username = "user1";
        String passwordHash = "encoded-password";
        Set<UserRole> roles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Set<SimpleGrantedAuthority> expectedAuthorities = Set.of(
                new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_CENTER_ADMIN"));
        AppUserEntity user = new AppUserEntity(userId, username, passwordHash, roles);
        ReflectionTestUtils.setField(user, "version", userVersion);
        when(appUserRepository.findByUsernameForShare(username)).thenReturn(Optional.of(user));

        UserDetails userDetails = assertDoesNotThrow(() -> appUserDetailsService.loadUserByUsername(username));

        AppUserDetails principal = assertInstanceOf(AppUserDetails.class, userDetails);
        assertEquals(userId, principal.getUserId());
        assertEquals(userVersion, principal.getVersion());
        assertEquals(username, userDetails.getUsername());
        assertEquals(passwordHash, userDetails.getPassword());
        assertEquals(expectedAuthorities, Set.copyOf(userDetails.getAuthorities()));
        verify(appUserRepository).findByUsernameForShare(username);
    }

    @Test
    public void shouldRejectLoadingUserDetailsWhenUsernameDoesNotExist() {
        String username = "unknown";
        when(appUserRepository.findByUsernameForShare(username)).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> appUserDetailsService.loadUserByUsername(username));

        verify(appUserRepository).findByUsernameForShare(username);
    }
}
