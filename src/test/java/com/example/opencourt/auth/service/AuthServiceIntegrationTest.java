package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.AccountVersionChangedException;
import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.ReusedRefreshTokenException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AuthServiceIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AuthService authService;

    @Autowired
    private AuthLoginTransaction authLoginTransaction;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private AuthRefreshTokenRepository authRefreshTokenRepository;

    @Autowired
    private RefreshTokenHasher refreshTokenHasher;

    @Value("${app.auth.refresh-token-ttl}")
    private Duration configuredRefreshTokenTtl;

    @MockitoSpyBean
    private JwtService jwtService;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private DatabaseJwtAuthoritiesConverter jwtAuthoritiesConverter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE auth_refresh_tokens, auth_sessions, app_users_role, app_users, "
                + "sports_center CASCADE");
    }

    @Test
    public void shouldRegisterUserAndIssueTokensWhenUsernameIsAvailable() {
        String username = "user1", password = "password123";
        RegisterRequest request = new RegisterRequest(username, password);

        LoginResponse response = assertDoesNotThrow(() -> authService.register(request));

        assertFalse(response.accessToken().isBlank());
        assertDoesNotThrow(() -> UUID.fromString(response.refreshToken()));
        assertEquals("Bearer", response.tokenType());
        AppUserEntity savedUser = appUserRepository.findByUsername(username).orElseThrow();
        assertNotNull(savedUser.getId());
        assertEquals(username, savedUser.getUsername());
        List<String> expectedRoles = List.of("USER");
        List<String> savedRoles = jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, savedUser.getId());
        assertEquals(expectedRoles, savedRoles);
        assertTrue(passwordEncoder.matches(password, savedUser.getPasswordHash()));

        String refreshTokenHash = refreshTokenHasher.sha256(response.refreshToken());
        Iterator<AuthRefreshTokenEntity> savedTokens = authRefreshTokenRepository.findAll().iterator();
        assertTrue(savedTokens.hasNext());
        AuthRefreshTokenEntity savedToken = savedTokens.next();
        assertFalse(savedTokens.hasNext());
        assertNotNull(savedToken.getId());
        assertEquals(refreshTokenHash, savedToken.getTokenHash());
        assertNull(savedToken.getUsedAt());
        assertTrue(savedToken.getExpiresAt().isAfter(Instant.now()));

        AuthSessionEntity savedSession = authSessionRepository.findById(savedToken.getSession().getId()).orElseThrow();
        assertEquals(savedUser.getId(), savedSession.getUser().getId());
        assertNull(savedSession.getRevokedAt());
    }

    @Test
    public void shouldReadRemainingRolesFromDatabaseWhenSameJwtIsUsedAfterRoleRevocation() {
        String username = "creator";
        RegisterRequest request = new RegisterRequest(username, "password123");
        LoginResponse response = assertDoesNotThrow(() -> authService.register(request));
        Long userId = appUserRepository.findByUsername(username).orElseThrow().getId();
        Jwt jwt = assertDoesNotThrow(() -> jwtDecoder.decode(response.accessToken()));
        jdbcTemplate.update("""
                INSERT INTO app_users_role (user_id, role)
                VALUES (?, 'CENTER_CREATOR'), (?, 'CENTER_ADMIN')
                """, userId, userId);
        Set<SimpleGrantedAuthority> expectedInitialAuthorities = Set.of(new SimpleGrantedAuthority("ROLE_USER"),
                new SimpleGrantedAuthority("ROLE_CENTER_CREATOR"), new SimpleGrantedAuthority("ROLE_CENTER_ADMIN"));
        Set<SimpleGrantedAuthority> expectedRemainingAuthorities = Set.of(
                new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_CENTER_ADMIN"));

        Collection<GrantedAuthority> initialAuthorities = assertDoesNotThrow(() -> jwtAuthoritiesConverter.convert(jwt));

        jdbcTemplate.update("DELETE FROM app_users_role WHERE user_id = ? AND role = 'CENTER_CREATOR'", userId);
        Collection<GrantedAuthority> remainingAuthorities =
                assertDoesNotThrow(() -> jwtAuthoritiesConverter.convert(jwt));

        assertEquals(expectedInitialAuthorities, Set.copyOf(initialAuthorities));
        assertEquals(expectedRemainingAuthorities, Set.copyOf(remainingAuthorities));
    }

    @Test
    public void shouldCreateSessionWhenLoginCredentialsAreValid() {
        String username = "user1", password = "password123";
        Duration refreshTokenTtl = Duration.ofDays(30);
        AppUserEntity user = appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password)));
        Long expectedUserId = user.getId();
        LoginRequest request = new LoginRequest(username, password);

        Instant beforeLogin = Instant.now();
        LoginResponse response = assertDoesNotThrow(() -> authService.login(request));
        Instant afterLogin = Instant.now();

        assertFalse(response.accessToken().isBlank());
        assertDoesNotThrow(() -> UUID.fromString(response.refreshToken()));
        assertEquals("Bearer", response.tokenType());
        String tokenHash = refreshTokenHasher.sha256(response.refreshToken());
        Iterator<AuthRefreshTokenEntity> savedTokens = authRefreshTokenRepository.findAll().iterator();
        assertTrue(savedTokens.hasNext());
        AuthRefreshTokenEntity savedToken = savedTokens.next();
        assertFalse(savedTokens.hasNext());
        assertEquals(tokenHash, savedToken.getTokenHash());
        AuthSessionEntity savedSession = authSessionRepository.findById(savedToken.getSession().getId()).orElseThrow();
        assertEquals(expectedUserId, savedSession.getUser().getId());
        assertNull(savedSession.getRevokedAt());
        assertNull(savedToken.getUsedAt());
        assertFalse(savedToken.getExpiresAt().isBefore(beforeLogin.plus(refreshTokenTtl)));
        assertFalse(savedToken.getExpiresAt().isAfter(afterLogin.plus(refreshTokenTtl)));
    }

    @Test
    public void shouldRejectSessionCreationWhenUserVersionIsStale() {
        AppUserEntity user = appUserRepository.save(new AppUserEntity("user1", "encoded-password"));
        Long userId = user.getId();
        long authenticatedVersion = user.getVersion();
        assertEquals(1, incrementUserVersion(userId));

        assertThrows(AccountVersionChangedException.class,
                () -> authLoginTransaction.issueAccessToken(userId, authenticatedVersion, "refresh-token-hash"));

        assertEquals(0, authSessionRepository.count());
        assertEquals(0, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRollBackLoginWhenAccessTokenGenerationFails() {
        String username = "user1", password = "password123";
        appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password)));
        LoginRequest request = new LoginRequest(username, password);
        doThrow(new IllegalStateException("JWT generation failed"))
                .when(jwtService).generateAccessToken(any(), anyLong());

        assertThrows(IllegalStateException.class, () -> authService.login(request));

        assertEquals(0, authSessionRepository.count());
        assertEquals(0, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRotateRefreshTokenWhenTokenIsValid() {
        String oldRefreshToken = "old-refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        saveRefreshToken(session, oldRefreshToken, null);

        Instant beforeRefresh = Instant.now();
        LoginResponse response = assertDoesNotThrow(() -> authService.refresh(oldRefreshToken));
        Instant afterRefresh = Instant.now();

        assertFalse(response.accessToken().isBlank());
        assertFalse(response.refreshToken().isBlank());
        assertNotEquals(oldRefreshToken, response.refreshToken());
        assertEquals("Bearer", response.tokenType());

        AuthRefreshTokenEntity oldToken = savedRefreshToken(oldRefreshToken);
        AuthRefreshTokenEntity newToken = savedRefreshToken(response.refreshToken());
        assertNotNull(oldToken.getUsedAt());
        assertNull(newToken.getUsedAt());
        assertEquals(sessionId, newToken.getSession().getId());
        assertNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        Instant earliestExpiry = beforeRefresh.plus(configuredRefreshTokenTtl).minusMillis(1);
        Instant latestExpiry = afterRefresh.plus(configuredRefreshTokenTtl).plusMillis(1);
        assertFalse(newToken.getExpiresAt().isBefore(earliestExpiry));
        assertFalse(newToken.getExpiresAt().isAfter(latestExpiry));
        assertEquals(2, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldPersistSessionRevocationWhenRefreshTokenIsReused() {
        String refreshToken = "used-refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        Instant usedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);
        saveRefreshToken(session, refreshToken, usedAt);

        assertThrows(ReusedRefreshTokenException.class, () -> authService.refresh(refreshToken));

        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertEquals(usedAt, savedRefreshToken(refreshToken).getUsedAt());
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldPersistSessionRevocationWhenUnusedRefreshTokenExpires() {
        String refreshToken = "expired-refresh-token";
        AuthSessionEntity session = saveSession(null);
        String tokenHash = refreshTokenHasher.sha256(refreshToken);
        AuthRefreshTokenEntity token = new AuthRefreshTokenEntity(session, tokenHash, Instant.now().minusSeconds(1));
        authRefreshTokenRepository.save(token);

        assertThrows(InvalidRefreshTokenException.class, () -> authService.refresh(refreshToken));

        assertNotNull(authSessionRepository.findById(session.getId()).orElseThrow().getRevokedAt());
        assertNull(savedRefreshToken(refreshToken).getUsedAt());
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @ParameterizedTest(name = "token was used: {0}")
    @ValueSource(booleans = {false, true})
    public void shouldRejectRefreshWhenSessionIsAlreadyRevoked(boolean tokenWasUsed) {
        String refreshToken = "refresh-token";
        Instant revokedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);
        AuthSessionEntity session = saveSession(revokedAt);
        Long sessionId = session.getId();
        Instant usedAt = tokenWasUsed ? revokedAt.minusSeconds(60) : null;
        saveRefreshToken(session, refreshToken, usedAt);

        assertThrows(InvalidRefreshTokenException.class, () -> authService.refresh(refreshToken));

        assertEquals(revokedAt, authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertEquals(usedAt, savedRefreshToken(refreshToken).getUsedAt());
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldKeepOtherSessionActiveWhenRefreshTokenIsReused() {
        String usedRefreshToken = "used-refresh-token", otherRefreshToken = "other-refresh-token";
        AuthSessionEntity session = saveSession(null);
        AuthSessionEntity otherSession = authSessionRepository.save(new AuthSessionEntity(session.getUser(), null));
        Long otherSessionId = otherSession.getId();
        saveRefreshToken(session, usedRefreshToken, Instant.now().minusSeconds(60));
        saveRefreshToken(otherSession, otherRefreshToken, null);

        assertThrows(ReusedRefreshTokenException.class, () -> authService.refresh(usedRefreshToken));

        assertNull(authSessionRepository.findById(otherSessionId).orElseThrow().getRevokedAt());
        AuthRefreshTokenEntity otherToken = savedRefreshToken(otherRefreshToken);
        assertEquals(otherSessionId, otherToken.getSession().getId());
        assertNull(otherToken.getUsedAt());
    }

    @Test
    public void shouldPersistSessionRevocationAndTokenUseWhenLogoutSucceeds() {
        String refreshToken = "refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        saveRefreshToken(session, refreshToken, null);

        Instant beforeLogout = Instant.now();
        assertDoesNotThrow(() -> authService.logout(refreshToken));
        Instant afterLogout = Instant.now();

        AuthRefreshTokenEntity savedToken = savedRefreshToken(refreshToken);
        Instant revokedAt = authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt();
        assertNotNull(savedToken.getUsedAt());
        assertNotNull(revokedAt);
        assertFalse(savedToken.getUsedAt().isBefore(beforeLogout));
        assertFalse(savedToken.getUsedAt().isAfter(afterLogout));
        assertFalse(revokedAt.isBefore(beforeLogout));
        assertFalse(revokedAt.isAfter(afterLogout));
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldPersistSessionRevocationWhenLogoutTokenIsReused() {
        String refreshToken = "used-refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        Instant usedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);
        saveRefreshToken(session, refreshToken, usedAt);

        assertThrows(ReusedRefreshTokenException.class, () -> authService.logout(refreshToken));

        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertEquals(usedAt, savedRefreshToken(refreshToken).getUsedAt());
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldPersistSessionRevocationWhenLogoutTokenIsExpired() {
        String refreshToken = "expired-refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        String tokenHash = refreshTokenHasher.sha256(refreshToken);
        authRefreshTokenRepository.save(new AuthRefreshTokenEntity(session, tokenHash, Instant.now().minusSeconds(60)));

        assertThrows(InvalidRefreshTokenException.class, () -> authService.logout(refreshToken));

        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertNull(savedRefreshToken(refreshToken).getUsedAt());
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldKeepOtherSessionActiveWhenLogoutSucceeds() {
        String refreshToken = "refresh-token", otherRefreshToken = "other-refresh-token";
        AuthSessionEntity session = saveSession(null);
        AuthSessionEntity otherSession = authSessionRepository.save(new AuthSessionEntity(session.getUser(), null));
        Long otherSessionId = otherSession.getId();
        saveRefreshToken(session, refreshToken, null);
        saveRefreshToken(otherSession, otherRefreshToken, null);

        assertDoesNotThrow(() -> authService.logout(refreshToken));

        assertNotNull(authSessionRepository.findById(session.getId()).orElseThrow().getRevokedAt());
        assertNull(authSessionRepository.findById(otherSessionId).orElseThrow().getRevokedAt());
        AuthRefreshTokenEntity otherToken = savedRefreshToken(otherRefreshToken);
        assertEquals(otherSessionId, otherToken.getSession().getId());
        assertNull(otherToken.getUsedAt());
    }

    @Test
    public void shouldRejectLogoutWhenSessionIsAlreadyRevoked() {
        String refreshToken = "refresh-token";
        Instant revokedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);
        AuthSessionEntity session = saveSession(revokedAt);
        Long sessionId = session.getId();
        saveRefreshToken(session, refreshToken, null);

        assertThrows(InvalidRefreshTokenException.class, () -> authService.logout(refreshToken));

        assertEquals(revokedAt, authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertNull(savedRefreshToken(refreshToken).getUsedAt());
    }

    @Test
    public void shouldRollBackRotationWhenAccessTokenGenerationFails() {
        String refreshToken = "refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        saveRefreshToken(session, refreshToken, null);
        String expectedMessage = "JWT generation failed";
        doThrow(new IllegalStateException(expectedMessage)).when(jwtService).generateAccessToken(any(), anyLong());

        IllegalStateException failure =
                assertThrows(IllegalStateException.class, () -> authService.refresh(refreshToken));

        assertEquals(expectedMessage, failure.getMessage());
        assertNull(savedRefreshToken(refreshToken).getUsedAt());
        assertNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertEquals(1, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRollBackRegistrationWhenAccessTokenGenerationFails() {
        String username = "user2";
        RegisterRequest request = new RegisterRequest(username, "password123");
        doThrow(new IllegalStateException("JWT generation failed"))
                .when(jwtService).generateAccessToken(any(), anyLong());

        assertThrows(IllegalStateException.class, () -> authService.register(request));

        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM app_users", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM auth_sessions", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM auth_refresh_tokens", Integer.class));
    }

    private AuthSessionEntity saveSession(Instant revokedAt) {
        AppUserEntity user = appUserRepository.save(new AppUserEntity("user1", passwordEncoder.encode("password123")));
        return authSessionRepository.save(new AuthSessionEntity(user, revokedAt));
    }

    private void saveRefreshToken(AuthSessionEntity session, String refreshToken, Instant usedAt) {
        String tokenHash = refreshTokenHasher.sha256(refreshToken);
        Instant expiresAt = Instant.now().plus(Duration.ofHours(1));
        AuthRefreshTokenEntity token = new AuthRefreshTokenEntity(session, tokenHash, expiresAt);
        token.setUsedAt(usedAt);
        authRefreshTokenRepository.save(token);
    }

    private AuthRefreshTokenEntity savedRefreshToken(String refreshToken) {
        String tokenHash = refreshTokenHasher.sha256(refreshToken);
        return authRefreshTokenRepository.findByTokenHash(tokenHash).orElseThrow();
    }

    private int incrementUserVersion(Long userId) {
        return jdbcTemplate.update("UPDATE app_users SET version = version + 1 WHERE id = ?", userId);
    }

}
