package com.example.opencourt.auth.service;

import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class DatabaseJwtAuthoritiesConverterTest {

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private AuthSessionRepository authSessionRepository;

    @Mock
    private JwtIdExtractor jwtIdExtractor;

    @InjectMocks
    private DatabaseJwtAuthoritiesConverter converter;

    @Test
    public void shouldReturnCurrentRolesWhenSessionIsActiveAndBelongsToUser() {
        Long userId = 5L;
        Long sessionId = 10L;
        Set<UserRole> roles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        AppUserEntity user = new AppUserEntity(userId, "player", "encoded-password", roles);
        AppUserEntity sessionUser = new AppUserEntity(userId, "player", "encoded-password", roles);
        AuthSessionEntity session = new AuthSessionEntity(sessionId, sessionUser, null);
        Set<GrantedAuthority> expectedAuthorities = Set.of(new SimpleGrantedAuthority("ROLE_USER"),
                new SimpleGrantedAuthority("ROLE_CENTER_CREATOR"), new SimpleGrantedAuthority("ROLE_CENTER_ADMIN"));
        Jwt jwt = jwtWithSubjectAndSessionId(userId.toString(), sessionId);
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(userId);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(authSessionRepository.findByIdForShare(sessionId)).thenReturn(Optional.of(session));

        Collection<GrantedAuthority> authorities = assertDoesNotThrow(() -> converter.convert(jwt));

        assertEquals(expectedAuthorities, Set.copyOf(authorities));
        verify(appUserRepository).findByIdForShare(userId);
        verify(authSessionRepository).findByIdForShare(sessionId);
    }

    @Test
    public void shouldRejectTokenBeforeDatabaseLookupWhenExtractorRejectsSubject() {
        Long sessionId = 10L;
        Jwt jwt = jwtWithSubjectAndSessionId("abc", sessionId);
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenThrow(new InvalidBearerTokenException("Invalid subject"));

        assertThrows(InvalidBearerTokenException.class, () -> converter.convert(jwt));

        verifyNoInteractions(appUserRepository, authSessionRepository);
    }

    @Test
    public void shouldRejectTokenBeforeDatabaseLookupWhenExtractorRejectsSessionId() {
        Jwt jwt = jwtWithSubjectAndSessionId("5", "abc");
        when(jwtIdExtractor.extractSessionId(jwt)).thenThrow(new InvalidBearerTokenException("Invalid session ID"));

        assertThrows(InvalidBearerTokenException.class, () -> converter.convert(jwt));

        verifyNoInteractions(appUserRepository, authSessionRepository);
    }

    @Test
    public void shouldRejectTokenWhenUserDoesNotExist() {
        Long userId = 5L;
        Long sessionId = 10L;
        Jwt jwt = jwtWithSubjectAndSessionId(userId.toString(), sessionId);
        String expectedMessage = "Invalid access token subject - subject isn't found";
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(userId);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.empty());

        InvalidBearerTokenException exception =
                assertThrows(InvalidBearerTokenException.class, () -> converter.convert(jwt));

        assertEquals(expectedMessage, exception.getMessage());
        verify(appUserRepository).findByIdForShare(userId);
    }

    @Test
    public void shouldRejectTokenWhenSessionDoesNotExist() {
        Long userId = 5L;
        Long sessionId = 10L;
        Jwt jwt = jwtWithSubjectAndSessionId(userId.toString(), sessionId);
        AppUserEntity user = new AppUserEntity(userId, "player", "encoded-password", Set.of(UserRole.USER));
        String expectedMessage = "Access token session was not found";
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(userId);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(authSessionRepository.findByIdForShare(sessionId)).thenReturn(Optional.empty());

        InvalidBearerTokenException exception =
                assertThrows(InvalidBearerTokenException.class, () -> converter.convert(jwt));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldRejectTokenWhenSessionIsRevoked() {
        Long userId = 5L;
        Long sessionId = 10L;
        Jwt jwt = jwtWithSubjectAndSessionId(userId.toString(), sessionId);
        AppUserEntity user = new AppUserEntity(userId, "player", "encoded-password", Set.of(UserRole.USER));
        AuthSessionEntity session = new AuthSessionEntity(sessionId, user, Instant.parse("2026-01-01T12:00:00Z"));
        String expectedMessage = "Access token session was revoked";
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(userId);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(authSessionRepository.findByIdForShare(sessionId)).thenReturn(Optional.of(session));

        InvalidBearerTokenException exception =
                assertThrows(InvalidBearerTokenException.class, () -> converter.convert(jwt));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldRejectTokenWhenSessionBelongsToAnotherUser() {
        Long userId = 5L;
        Long sessionId = 10L;
        Jwt jwt = jwtWithSubjectAndSessionId(userId.toString(), sessionId);
        AppUserEntity user = new AppUserEntity(userId, "player", "encoded-password", Set.of(UserRole.USER));
        AppUserEntity sessionUser = new AppUserEntity(6L, "creator", "encoded-password", Set.of(UserRole.USER));
        AuthSessionEntity session = new AuthSessionEntity(sessionId, sessionUser, null);
        String expectedMessage = "Access token session does not belong to the user";
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(userId);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(authSessionRepository.findByIdForShare(sessionId)).thenReturn(Optional.of(session));

        InvalidBearerTokenException exception =
                assertThrows(InvalidBearerTokenException.class, () -> converter.convert(jwt));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldUseRemainingRolesWhenSameTokenIsConvertedAfterRoleRevocation() {
        Long userId = 5L;
        Long sessionId = 10L;
        Jwt jwt = jwtWithSubjectAndSessionId(userId.toString(), sessionId);
        Set<UserRole> creatorRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<UserRole> remainingRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserEntity creator = new AppUserEntity(userId, "player", "encoded-password", creatorRoles);
        AppUserEntity centerAdmin = new AppUserEntity(userId, "player", "encoded-password", remainingRoles);
        AuthSessionEntity session = new AuthSessionEntity(sessionId, creator, null);
        GrantedAuthority creatorAuthority = new SimpleGrantedAuthority("ROLE_CENTER_CREATOR");
        GrantedAuthority userAuthority = new SimpleGrantedAuthority("ROLE_USER");
        GrantedAuthority adminAuthority = new SimpleGrantedAuthority("ROLE_CENTER_ADMIN");
        Set<GrantedAuthority> expectedCreatorAuthorities = Set.of(userAuthority, creatorAuthority, adminAuthority);
        Set<GrantedAuthority> expectedRemainingAuthorities = Set.of(userAuthority, adminAuthority);
        when(jwtIdExtractor.extractSessionId(jwt)).thenReturn(sessionId);
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(userId);
        when(appUserRepository.findByIdForShare(userId))
                .thenReturn(Optional.of(creator))
                .thenReturn(Optional.of(centerAdmin));
        when(authSessionRepository.findByIdForShare(sessionId)).thenReturn(Optional.of(session));

        Collection<GrantedAuthority> creatorAuthorities = assertDoesNotThrow(() -> converter.convert(jwt));
        Collection<GrantedAuthority> remainingAuthorities = assertDoesNotThrow(() -> converter.convert(jwt));

        assertEquals(expectedCreatorAuthorities, Set.copyOf(creatorAuthorities));
        assertEquals(expectedRemainingAuthorities, Set.copyOf(remainingAuthorities));
    }

    private Jwt jwtWithSubjectAndSessionId(String subject, Object sessionId) {
        return Jwt.withTokenValue("access-token")
                .header("alg", "HS256")
                .claim("iss", "opencourt")
                .claim("sessionId", sessionId)
                .subject(subject)
                .build();
    }
}
