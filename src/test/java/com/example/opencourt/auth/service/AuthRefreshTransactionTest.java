package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.ReusedRefreshTokenException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.mapper.AppUserMapper;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AuthRefreshTransactionTest {

    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(30);

    @Mock
    private RefreshTokenHasher refreshTokenHasher;

    @Mock
    private JwtService jwtService;

    @Mock
    private AppUserMapper appUserMapper;

    @Mock
    private AuthSessionRepository authSessionRepository;

    @Mock
    private AuthRefreshTokenRepository authRefreshTokenRepository;

    @InjectMocks
    private AuthRefreshTransaction authRefreshTransaction;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authRefreshTransaction, "refreshTokenTtl", REFRESH_TOKEN_TTL);
    }

    @Test
    public void shouldRotateRefreshTokenWhenTokenIsValid() {
        Long sessionId = 2L;
        String oldTokenHash = "old-token-hash";
        String newTokenHash = "new-token-hash";
        String accessToken = "access-token";
        Set<UserRole> roles = Set.of(UserRole.USER);
        AppUserEntity userEntity = new AppUserEntity(1L, "user1", "encoded-password", roles);
        AppUser appUser = new AppUser(1L, "user1", roles);
        AuthSessionEntity session = new AuthSessionEntity(sessionId, userEntity, null);
        AuthRefreshTokenEntity oldToken = new AuthRefreshTokenEntity(
                session, oldTokenHash, Instant.now().plus(Duration.ofDays(1)));
        ArgumentCaptor<AuthRefreshTokenEntity> tokenCaptor = ArgumentCaptor.forClass(AuthRefreshTokenEntity.class);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(oldTokenHash)).thenReturn(Optional.of(oldToken));
        when(refreshTokenHasher.sha256(anyString())).thenReturn(newTokenHash);
        when(appUserMapper.toModel(userEntity)).thenReturn(appUser);
        when(jwtService.generateAccessToken(appUser, sessionId)).thenReturn(accessToken);

        Instant beforeRefresh = Instant.now();
        LoginResponse response = assertDoesNotThrow(() -> authRefreshTransaction.refresh(sessionId, oldTokenHash));
        Instant afterRefresh = Instant.now();

        assertFalse(response.refreshToken().isBlank());
        LoginResponse expectedResponse = new LoginResponse(accessToken, response.refreshToken(), "Bearer");
        assertEquals(expectedResponse, response);
        assertNotNull(oldToken.getUsedAt());
        assertNull(session.getRevokedAt());
        verify(refreshTokenHasher).sha256(response.refreshToken());
        verify(authRefreshTokenRepository).save(tokenCaptor.capture());
        AuthRefreshTokenEntity newToken = tokenCaptor.getValue();
        assertEquals(sessionId, newToken.getSession().getId());
        assertEquals(newTokenHash, newToken.getTokenHash());
        assertNull(newToken.getUsedAt());
        assertFalse(newToken.getExpiresAt().isBefore(beforeRefresh.plus(REFRESH_TOKEN_TTL)));
        assertFalse(newToken.getExpiresAt().isAfter(afterRefresh.plus(REFRESH_TOKEN_TTL)));
    }

    @Test
    public void shouldRejectRefreshWhenSessionDoesNotExist() {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.empty());

        assertThrows(InvalidRefreshTokenException.class, () -> authRefreshTransaction.refresh(sessionId, tokenHash));

        assertNoTokensIssued();
    }

    @Test
    public void shouldRejectRefreshWhenTokenDoesNotExist() {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        AuthSessionEntity session = session(sessionId, null);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.empty());

        assertThrows(InvalidRefreshTokenException.class, () -> authRefreshTransaction.refresh(sessionId, tokenHash));

        assertNull(session.getRevokedAt());
        assertNoTokensIssued();
    }

    @Test
    public void shouldRejectRefreshWhenUnusedTokenIsExpired() {
        Long sessionId = 2L;
        String tokenHash = "expired-token-hash";
        AuthSessionEntity session = session(sessionId, null);
        Instant expiresAt = Instant.now().minusSeconds(1);
        AuthRefreshTokenEntity expiredToken = new AuthRefreshTokenEntity(session, tokenHash, expiresAt);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(expiredToken));

        assertThrows(InvalidRefreshTokenException.class, () -> authRefreshTransaction.refresh(sessionId, tokenHash));

        assertNull(expiredToken.getUsedAt());
        assertNotNull(session.getRevokedAt());
        assertNoTokensIssued();
    }

    @ParameterizedTest(name = "token was used: {0}")
    @ValueSource(booleans = {false, true})
    public void shouldRejectRefreshWhenSessionIsRevoked(boolean tokenWasUsed) {
        Long sessionId = 2L;
        String tokenHash = "token-hash";
        Instant revokedAt = Instant.now().minusSeconds(1);
        AuthSessionEntity session = session(sessionId, revokedAt);
        AuthRefreshTokenEntity token = new AuthRefreshTokenEntity(
                session, tokenHash, Instant.now().plus(Duration.ofDays(1)));
        Instant usedAt = tokenWasUsed ? revokedAt.minusSeconds(1) : null;
        token.setUsedAt(usedAt);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        lenient().when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        assertThrows(InvalidRefreshTokenException.class, () -> authRefreshTransaction.refresh(sessionId, tokenHash));

        assertEquals(usedAt, token.getUsedAt());
        assertEquals(revokedAt, session.getRevokedAt());
        assertNoTokensIssued();
    }

    @ParameterizedTest(name = "token expires in {0} seconds")
    @ValueSource(longs = {3600, -3600})
    public void shouldRevokeSessionWhenRefreshTokenIsReused(long secondsUntilExpiry) {
        Long sessionId = 2L;
        String tokenHash = "used-token-hash";
        AuthSessionEntity session = session(sessionId, null);
        Instant now = Instant.now();
        AuthRefreshTokenEntity usedToken = new AuthRefreshTokenEntity(
                session, tokenHash, now.plusSeconds(secondsUntilExpiry));
        Instant usedAt = now.minus(Duration.ofHours(2));
        usedToken.setUsedAt(usedAt);
        when(authSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(usedToken));

        assertThrows(ReusedRefreshTokenException.class, () -> authRefreshTransaction.refresh(sessionId, tokenHash));

        assertNotNull(session.getRevokedAt());
        assertEquals(usedAt, usedToken.getUsedAt());
        assertNoTokensIssued();
    }

    private AuthSessionEntity session(Long sessionId, Instant revokedAt) {
        AppUserEntity user = new AppUserEntity(1L, "user1", "encoded-password", Set.of(UserRole.USER));
        return new AuthSessionEntity(sessionId, user, revokedAt);
    }

    private void assertNoTokensIssued() {
        verify(authRefreshTokenRepository, never()).save(any());
        verifyNoInteractions(jwtService);
    }
}
