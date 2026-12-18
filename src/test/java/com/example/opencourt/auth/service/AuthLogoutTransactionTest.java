package com.example.opencourt.auth.service;

import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.ReusedRefreshTokenException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AuthLogoutTransactionTest {

    @Mock
    private AuthSessionRepository authSessionRepository;

    @Mock
    private AuthRefreshTokenRepository authRefreshTokenRepository;

    @InjectMocks
    private AuthLogoutTransaction authLogoutTransaction;

    @Test
    public void shouldRevokeSessionAndUseRefreshTokenWhenTokenIsValid() {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        AuthSessionEntity session = session(sessionId, null);
        AuthRefreshTokenEntity token = token(session, tokenHash, Instant.now().plusSeconds(3600));
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        Instant beforeLogout = Instant.now();
        assertDoesNotThrow(() -> authLogoutTransaction.logout(sessionId, tokenHash));
        Instant afterLogout = Instant.now();

        assertFalse(token.getUsedAt().isBefore(beforeLogout));
        assertFalse(token.getUsedAt().isAfter(afterLogout));
        assertFalse(session.getRevokedAt().isBefore(beforeLogout));
        assertFalse(session.getRevokedAt().isAfter(afterLogout));
        verify(authSessionRepository).findByIdForUpdate(sessionId);
        verify(authRefreshTokenRepository).findByTokenHash(tokenHash);
    }

    @Test
    public void shouldRejectLogoutWhenSessionDoesNotExist() {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.empty());

        assertThrows(InvalidRefreshTokenException.class, () -> authLogoutTransaction.logout(sessionId, tokenHash));
    }

    @Test
    public void shouldRejectLogoutWhenSessionIsAlreadyRevoked() {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        Instant revokedAt = Instant.now().minusSeconds(60);
        AuthSessionEntity session = session(sessionId, revokedAt);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));

        assertThrows(InvalidRefreshTokenException.class, () -> authLogoutTransaction.logout(sessionId, tokenHash));

        assertEquals(revokedAt, session.getRevokedAt());
    }

    @Test
    public void shouldRejectLogoutWhenTokenDoesNotExist() {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        AuthSessionEntity session = session(sessionId, null);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.empty());

        assertThrows(InvalidRefreshTokenException.class, () -> authLogoutTransaction.logout(sessionId, tokenHash));

        assertNull(session.getRevokedAt());
    }

    @ParameterizedTest(name = "token expires in {0} seconds")
    @ValueSource(longs = {3600, -3600})
    public void shouldRevokeSessionWhenRefreshTokenIsReused(long secondsUntilExpiry) {
        Long sessionId = 2L;
        String tokenHash = "used-token-hash";
        AuthSessionEntity session = session(sessionId, null);
        Instant usedAt = Instant.now().minusSeconds(7200);
        AuthRefreshTokenEntity token = token(session, tokenHash, Instant.now().plusSeconds(secondsUntilExpiry));
        token.setUsedAt(usedAt);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        Instant beforeLogout = Instant.now();
        assertThrows(ReusedRefreshTokenException.class, () -> authLogoutTransaction.logout(sessionId, tokenHash));
        Instant afterLogout = Instant.now();

        assertEquals(usedAt, token.getUsedAt());
        assertFalse(session.getRevokedAt().isBefore(beforeLogout));
        assertFalse(session.getRevokedAt().isAfter(afterLogout));
    }

    @Test
    public void shouldRevokeSessionWhenUnusedRefreshTokenIsExpired() {
        Long sessionId = 2L;
        String tokenHash = "expired-token-hash";
        AuthSessionEntity session = session(sessionId, null);
        AuthRefreshTokenEntity token = token(session, tokenHash, Instant.now().minusSeconds(60));
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        Instant beforeLogout = Instant.now();
        assertThrows(InvalidRefreshTokenException.class, () -> authLogoutTransaction.logout(sessionId, tokenHash));
        Instant afterLogout = Instant.now();

        assertNull(token.getUsedAt());
        assertFalse(session.getRevokedAt().isBefore(beforeLogout));
        assertFalse(session.getRevokedAt().isAfter(afterLogout));
    }

    private AuthSessionEntity session(Long sessionId, Instant revokedAt) {
        AppUserEntity user = new AppUserEntity(1L, "user1", "encoded-password", Set.of(UserRole.USER));
        return new AuthSessionEntity(sessionId, user, revokedAt);
    }

    private AuthRefreshTokenEntity token(AuthSessionEntity session, String tokenHash, Instant expiresAt) {
        return new AuthRefreshTokenEntity(session, tokenHash, expiresAt);
    }
}
