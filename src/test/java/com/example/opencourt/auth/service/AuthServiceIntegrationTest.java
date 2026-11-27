package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.AccountVersionChangedException;
import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.ReusedRefreshTokenException;
import com.example.opencourt.auth.exception.UsernameAlreadyExistsException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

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

    @MockitoSpyBean
    private AuthenticationManager authenticationManager;

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoSpyBean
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
    public void shouldRetryLoginWhenRoleChangesAfterAuthentication() throws Exception {
        String username = "user1", password = "password123";
        Long userId = appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password))).getId();
        LoginRequest request = new LoginRequest(username, password);
        CountDownLatch authenticationCompleted = new CountDownLatch(1);
        CountDownLatch continueLogin = new CountDownLatch(1);
        AtomicBoolean firstAuthentication = new AtomicBoolean(true);

        doAnswer(invocation -> {
            Authentication authentication = (Authentication) invocation.callRealMethod();
            if (firstAuthentication.compareAndSet(true, false)) {
                authenticationCompleted.countDown();
                assertTrue(continueLogin.await(10, TimeUnit.SECONDS), "Login was not released after authentication");
            }
            return authentication;
        }).when(authenticationManager).authenticate(any(Authentication.class));

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<LoginResponse> login = executor.submit(() -> authService.login(request));
            try {
                assertTrue(authenticationCompleted.await(5, TimeUnit.SECONDS), "Authentication did not complete");
                Future<Integer> update = executor.submit(() -> grantRoleAndIncrementUserVersion(userId,
                        UserRole.CENTER_ADMIN));
                assertEquals(1, update.get(5, TimeUnit.SECONDS));
                continueLogin.countDown();

                assertDoesNotThrow(() -> login.get(5, TimeUnit.SECONDS));
                verify(authenticationManager, times(2)).authenticate(any(Authentication.class));
                assertEquals(1, authSessionRepository.count());
                assertEquals(1, authRefreshTokenRepository.count());
            } finally {
                continueLogin.countDown();
            }
        }
    }

    @Test
    public void shouldRejectOldPasswordWhenPasswordChangesBeforeLoginRetry() {
        String username = "user1", password = "password123";
        String newPasswordHash = passwordEncoder.encode("new-password123");
        Long userId = appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password))).getId();
        LoginRequest request = new LoginRequest(username, password);
        afterSuccessfulAuthentication(() -> assertEquals(1, jdbcTemplate.update(
                "UPDATE app_users SET password_hash = ?, version = version + 1 WHERE id = ?",
                newPasswordHash, userId)));

        assertThrows(BadCredentialsException.class, () -> authService.login(request));

        verify(authenticationManager, times(2)).authenticate(any(Authentication.class));
        assertEquals(0, authSessionRepository.count());
        assertEquals(0, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRejectLoginWithoutRetryWhenUserIsDeletedAfterAuthentication() {
        String username = "user1", password = "password123";
        Long userId = appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password))).getId();
        LoginRequest request = new LoginRequest(username, password);
        afterSuccessfulAuthentication(() -> assertEquals(1,
                jdbcTemplate.update("DELETE FROM app_users WHERE id = ?", userId)));

        assertThrows(BadCredentialsException.class, () -> authService.login(request));

        verify(authenticationManager).authenticate(any(Authentication.class));
        assertEquals(0, authSessionRepository.count());
        assertEquals(0, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRejectLoginWhenUserVersionChangesOnBothAttempts() {
        String username = "user1", password = "password123";
        Long userId = appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password))).getId();
        LoginRequest request = new LoginRequest(username, password);
        afterSuccessfulAuthentication(() -> assertEquals(1, incrementUserVersion(userId)));

        assertThrows(AccountVersionChangedException.class, () -> authService.login(request));

        verify(authenticationManager, times(2)).authenticate(any(Authentication.class));
        assertEquals(0, authSessionRepository.count());
        assertEquals(0, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldDelayUserUpdateUntilLoginCommits() throws Exception {
        String username = "user1", password = "password123";
        Long userId = appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password))).getId();
        LoginRequest request = new LoginRequest(username, password);
        CountDownLatch signingStarted = new CountDownLatch(1);
        CountDownLatch continueLogin = new CountDownLatch(1);
        AtomicInteger loginPid = new AtomicInteger();

        doAnswer(invocation -> {
            loginPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            signingStarted.countDown();
            assertTrue(continueLogin.await(10, TimeUnit.SECONDS), "Login was not released during JWT signing");
            return invocation.callRealMethod();
        }).when(jwtService).generateAccessToken(any(), anyLong());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<LoginResponse> login = executor.submit(() -> authService.login(request));
            try {
                assertTrue(signingStarted.await(5, TimeUnit.SECONDS), "Login did not reach JWT signing");
                Future<Integer> update = executor.submit(() -> incrementUserVersion(userId));
                await().atMost(Duration.ofSeconds(5)).until(() -> isUserUpdateBlockedBy(loginPid.get()));
                continueLogin.countDown();

                assertDoesNotThrow(() -> login.get(5, TimeUnit.SECONDS));
                assertEquals(1, update.get(5, TimeUnit.SECONDS));
                assertEquals(1, authSessionRepository.count());
            } finally {
                continueLogin.countDown();
            }
        }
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
    public void shouldDetectReuseWhenTwoRequestsRefreshTheSameToken() throws Exception {
        String refreshToken = "refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        saveRefreshToken(session, refreshToken, null);
        CountDownLatch signingStarted = new CountDownLatch(1);
        CountDownLatch finishSigning = new CountDownLatch(1);
        AtomicInteger firstRefreshPid = new AtomicInteger();
        AtomicBoolean firstSigning = new AtomicBoolean(true);

        doAnswer(invocation -> {
            if (firstSigning.compareAndSet(true, false)) {
                firstRefreshPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                signingStarted.countDown();
                assertTrue(finishSigning.await(10, TimeUnit.SECONDS), "First refresh was not released");
            }
            return invocation.callRealMethod();
        }).when(jwtService).generateAccessToken(any(), anyLong());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<LoginResponse> firstRefresh = executor.submit(() -> authService.refresh(refreshToken));
            try {
                assertTrue(signingStarted.await(5, TimeUnit.SECONDS), "First refresh did not reach JWT signing");
                Future<LoginResponse> secondRefresh = executor.submit(() -> authService.refresh(refreshToken));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(firstRefreshPid.get()));
                finishSigning.countDown();

                assertDoesNotThrow(() -> firstRefresh.get(5, TimeUnit.SECONDS));
                ExecutionException failure =
                        assertThrows(ExecutionException.class, () -> secondRefresh.get(5, TimeUnit.SECONDS));
                assertInstanceOf(ReusedRefreshTokenException.class, failure.getCause());
            } finally {
                finishSigning.countDown();
            }
        }

        assertNotNull(savedRefreshToken(refreshToken).getUsedAt());
        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertEquals(2, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRevokeSessionWhenLogoutReusesTokenAfterConcurrentRefresh() throws Exception {
        String refreshToken = "refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        saveRefreshToken(session, refreshToken, null);
        CountDownLatch refreshingLock = new CountDownLatch(1);
        CountDownLatch finishLock = new CountDownLatch(1);
        AtomicBoolean firstRefresh = new AtomicBoolean(true);
        AtomicInteger refreshPid = new AtomicInteger();
        doAnswer(invocation -> {
            if (firstRefresh.compareAndSet(true, false)) {
                refreshPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                refreshingLock.countDown();
                assertTrue(finishLock.await(10, TimeUnit.SECONDS), "First refresh was not released");
            }
            return invocation.callRealMethod();
        }).when(jwtService).generateAccessToken(any(), anyLong());
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<LoginResponse> refresh = executor.submit(() -> authService.refresh(refreshToken));
            try {
                assertTrue(refreshingLock.await(5, TimeUnit.SECONDS));
                Future<?> logout = executor.submit(() -> authService.logout(refreshToken));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(refreshPid.get()));
                finishLock.countDown();

                assertDoesNotThrow(() -> refresh.get(5, TimeUnit.SECONDS));
                ExecutionException failure =
                        assertThrows(ExecutionException.class, () -> logout.get(5, TimeUnit.SECONDS));
                assertInstanceOf(ReusedRefreshTokenException.class, failure.getCause());
            } finally {
                finishLock.countDown();
            }
        }
        assertNotNull(savedRefreshToken(refreshToken).getUsedAt());
        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
        assertEquals(2, authRefreshTokenRepository.count());
    }

    @Test
    public void shouldRejectRefreshWhenConcurrentLogoutRevokesSessionFirst() throws Exception {
        String refreshToken = "refresh-token";
        AuthSessionEntity sessionEntity = saveSession(null);
        Long sessionId = sessionEntity.getId();
        saveRefreshToken(sessionEntity, refreshToken, null);

        CountDownLatch logoutLock = new CountDownLatch(1);
        CountDownLatch finishLock = new CountDownLatch(1);
        AtomicInteger blockingPid = new AtomicInteger();
        AtomicBoolean isLogout = new AtomicBoolean(true);
        Answer<?> originalAnswer =
                Mockito.mockingDetails(authSessionRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            if (isLogout.compareAndSet(true, false)) {
                blockingPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                logoutLock.countDown();
                assertTrue(finishLock.await(10, TimeUnit.SECONDS), "Logout was not released");
            }
            return result;
        }).when(authSessionRepository).findByIdForUpdate(sessionId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> logout = executor.submit(() -> authService.logout(refreshToken));
            try {
                assertTrue(logoutLock.await(5, TimeUnit.SECONDS));
                Future<?> refresh = executor.submit(() -> authService.refresh(refreshToken));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(blockingPid.get()));
                finishLock.countDown();

                assertDoesNotThrow(() -> logout.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> refresh.get(5, TimeUnit.SECONDS));
                assertInstanceOf(InvalidRefreshTokenException.class, failure.getCause());
            } finally {
                finishLock.countDown();
            }
            assertNotNull(savedRefreshToken(refreshToken).getUsedAt());
            assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
            assertEquals(1, authRefreshTokenRepository.count());
        }
    }

    @Test
    public void shouldRejectSecondLogoutWhenTwoRequestsUseTheSameToken() throws Exception {
        String refreshToken = "refresh-token";
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        saveRefreshToken(session, refreshToken, null);
        CountDownLatch sessionLocked = new CountDownLatch(1);
        CountDownLatch finishFirstLogout = new CountDownLatch(1);
        AtomicInteger firstLogoutPid = new AtomicInteger();
        AtomicBoolean firstLock = new AtomicBoolean(true);
        Answer<?> originalAnswer =
                Mockito.mockingDetails(authSessionRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            if (firstLock.compareAndSet(true, false)) {
                firstLogoutPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
                sessionLocked.countDown();
                assertTrue(finishFirstLogout.await(10, TimeUnit.SECONDS), "First logout was not released");
            }
            return result;
        }).when(authSessionRepository).findByIdForUpdate(sessionId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstLogout = executor.submit(() -> authService.logout(refreshToken));
            try {
                assertTrue(sessionLocked.await(5, TimeUnit.SECONDS), "First logout did not lock the session");
                Future<?> secondLogout = executor.submit(() -> authService.logout(refreshToken));
                await().atMost(Duration.ofSeconds(5)).until(() -> isRequestBlockedBy(firstLogoutPid.get()));
                finishFirstLogout.countDown();

                assertDoesNotThrow(() -> firstLogout.get(5, TimeUnit.SECONDS));
                ExecutionException failure =
                        assertThrows(ExecutionException.class, () -> secondLogout.get(5, TimeUnit.SECONDS));
                assertInstanceOf(InvalidRefreshTokenException.class, failure.getCause());
            } finally {
                finishFirstLogout.countDown();
            }
        }

        assertNotNull(savedRefreshToken(refreshToken).getUsedAt());
        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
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

    @Test
    public void shouldRejectRegistrationWhenUsernameIsTakenAfterAvailabilityCheck() throws Exception {
        String username = "user1", passwordRejected = "password_rejected", passwordFinished = "password_finished";
        RegisterRequest registerFinished = new RegisterRequest(username, passwordFinished);
        RegisterRequest registerRejected = new RegisterRequest(username, passwordRejected);

        CountDownLatch firstCheckCompleted = new CountDownLatch(1);
        CountDownLatch allowFirstToContinue = new CountDownLatch(1);
        AtomicBoolean firstCall = new AtomicBoolean(true);
        AtomicReference<Boolean> firstCheckResult = new AtomicReference<>();

        Answer<?> originalAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();

        doAnswer(invocation -> {
            Object result = originalAnswer.answer(invocation);
            if (firstCall.compareAndSet(true, false)) {
                firstCheckResult.set((Boolean) result);
                firstCheckCompleted.countDown();
                if (!allowFirstToContinue.await(30, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timeout waiting for the second registration");
                }
            }
            return result;
        }).when(appUserRepository).existsByUsername(username);

        ExecutorService executorService = Executors.newFixedThreadPool(2);
        try {
            // T1
            Future<?> rejectedFuture = executorService.submit(() -> authService.register(registerRejected));
            assertTrue(firstCheckCompleted.await(5, TimeUnit.SECONDS));
            assertEquals(Boolean.FALSE, firstCheckResult.get());

            // T2
            Future<LoginResponse> finishedFuture = executorService.submit(() -> authService.register(registerFinished));
            LoginResponse response = finishedFuture.get(10, TimeUnit.SECONDS);

            assertNotNull(response);
            assertFalse(response.accessToken().isBlank());
            assertFalse(response.refreshToken().isBlank());
            assertEquals("Bearer", response.tokenType());
            assertFalse(rejectedFuture.isDone());

            allowFirstToContinue.countDown();

            ExecutionException failure = assertThrows(
                    ExecutionException.class, () -> rejectedFuture.get(5, TimeUnit.SECONDS));
            assertInstanceOf(UsernameAlreadyExistsException.class, failure.getCause());
        } finally {
            allowFirstToContinue.countDown();
            executorService.shutdown();

            if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        }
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

    private boolean isRequestBlockedBy(int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_stat_activity
                    WHERE ? = ANY(pg_blocking_pids(pid))
                )
                """, Boolean.class, blockingPid));
    }

    private void afterSuccessfulAuthentication(Runnable action) {
        doAnswer(invocation -> {
            Object authentication = invocation.callRealMethod();
            action.run();
            return authentication;
        }).when(authenticationManager).authenticate(any(Authentication.class));
    }

    private int incrementUserVersion(Long userId) {
        return jdbcTemplate.update("UPDATE app_users SET version = version + 1 WHERE id = ?", userId);
    }

    private int grantRoleAndIncrementUserVersion(Long userId, UserRole role) {
        return jdbcTemplate.update("""
                WITH updated_user AS (
                    UPDATE app_users SET version = version + 1 WHERE id = ?
                    RETURNING id
                )
                INSERT INTO app_users_role (user_id, role)
                SELECT id, ? FROM updated_user
                """, userId, role.name());
    }

    private boolean isUserUpdateBlockedBy(int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_stat_activity
                    WHERE query LIKE 'UPDATE app_users SET version = %'
                      AND ? = ANY(pg_blocking_pids(pid))
                )
                """, Boolean.class, blockingPid));
    }
}
