package com.example.opencourt.auth.concurrency;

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
import com.example.opencourt.auth.service.AppUserDetailsService;
import com.example.opencourt.auth.service.AuthService;
import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.example.opencourt.auth.service.JwtService;
import com.example.opencourt.auth.service.RefreshTokenHasher;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.UserRoleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AuthConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AuthService authService;

    @Autowired
    private AppUserDetailsService appUserDetailsService;

    @Autowired
    private DatabaseJwtAuthoritiesConverter databaseJwtAuthoritiesConverter;

    @Autowired
    private UserRoleService userRoleService;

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

    @MockitoSpyBean
    private JwtService jwtService;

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
    public void shouldDelayRoleRevocationUntilJwtAuthoritiesAreConverted() throws Exception {
        AuthSessionEntity session = saveSession(null);
        Long userId = session.getUser().getId(), sessionId = session.getId();
        userRoleService.addRole(userId, UserRole.CENTER_ADMIN);
        Jwt jwt = jwt(session);
        Set<GrantedAuthority> expectedAuthorities = Set.of(
                new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_CENTER_ADMIN"));
        Set<String> expectedRoles = Set.of("USER");
        CountDownLatch sessionLocked = new CountDownLatch(1), finishConversion = new CountDownLatch(1);
        AtomicInteger conversionPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        Answer<?> sessionRepositoryAnswer =
                Mockito.mockingDetails(authSessionRepository).getMockCreationSettings().getDefaultAnswer();
        Answer<?> userRepositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = sessionRepositoryAnswer.answer(invocation);
            conversionPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            sessionLocked.countDown();
            assertTrue(finishConversion.await(10, TimeUnit.SECONDS), "JWT conversion was not released");
            return result;
        }).when(authSessionRepository).findByIdForShare(sessionId);
        doAnswer(invocation -> {
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return userRepositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Collection<GrantedAuthority>> conversion =
                    executor.submit(() -> databaseJwtAuthoritiesConverter.convert(jwt));
            try {
                assertTrue(sessionLocked.await(5, TimeUnit.SECONDS), "JWT conversion did not acquire the locks");
                Future<?> revocation = executor.submit(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(revocationPid.get(), conversionPid.get()));
                assertFalse(conversion.isDone());
                assertFalse(revocation.isDone());
                finishConversion.countDown();

                Collection<GrantedAuthority> authorities = assertDoesNotThrow(() -> conversion.get(5, TimeUnit.SECONDS));
                assertEquals(expectedAuthorities, Set.copyOf(authorities));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishConversion.countDown();
            }
        }

        Set<String> actualRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
        assertEquals(expectedRoles, actualRoles);
    }

    @Test
    public void shouldConvertUpdatedJwtAuthoritiesWhenRoleRevocationLocksUserFirst() throws Exception {
        AuthSessionEntity session = saveSession(null);
        Long userId = session.getUser().getId();
        userRoleService.addRole(userId, UserRole.CENTER_ADMIN);
        Jwt jwt = jwt(session);
        Set<GrantedAuthority> expectedAuthorities = Set.of(new SimpleGrantedAuthority("ROLE_USER"));
        Set<String> expectedRoles = Set.of("USER");
        CountDownLatch userLocked = new CountDownLatch(1), finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger(), conversionPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Role revocation was not released");
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);
        doAnswer(invocation -> {
            conversionPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForShare(userId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "Role revocation did not lock the user");
                Future<Collection<GrantedAuthority>> conversion =
                        executor.submit(() -> databaseJwtAuthoritiesConverter.convert(jwt));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(conversionPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(conversion.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                Collection<GrantedAuthority> authorities = assertDoesNotThrow(() -> conversion.get(5, TimeUnit.SECONDS));
                assertEquals(expectedAuthorities, Set.copyOf(authorities));
            } finally {
                finishRevocation.countDown();
            }
        }

        Set<String> actualRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
        assertEquals(expectedRoles, actualRoles);
    }

    @Test
    public void shouldDelayLogoutUntilJwtAuthoritiesAreConverted() throws Exception {
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        String refreshToken = "refresh-token";
        saveRefreshToken(session, refreshToken, null);
        Jwt jwt = jwt(session);
        Set<GrantedAuthority> expectedAuthorities = Set.of(new SimpleGrantedAuthority("ROLE_USER"));
        CountDownLatch sessionLocked = new CountDownLatch(1), finishConversion = new CountDownLatch(1);
        AtomicInteger conversionPid = new AtomicInteger(), logoutPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(authSessionRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            conversionPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            sessionLocked.countDown();
            assertTrue(finishConversion.await(10, TimeUnit.SECONDS), "JWT conversion was not released");
            return result;
        }).when(authSessionRepository).findByIdForShare(sessionId);
        doAnswer(invocation -> {
            logoutPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return repositoryAnswer.answer(invocation);
        }).when(authSessionRepository).findByIdForUpdate(sessionId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Collection<GrantedAuthority>> conversion =
                    executor.submit(() -> databaseJwtAuthoritiesConverter.convert(jwt));
            try {
                assertTrue(sessionLocked.await(5, TimeUnit.SECONDS), "JWT conversion did not lock the session");
                Future<?> logout = executor.submit(() -> authService.logout(refreshToken));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(logoutPid.get(), conversionPid.get()));
                assertFalse(conversion.isDone());
                assertFalse(logout.isDone());
                finishConversion.countDown();

                Collection<GrantedAuthority> authorities = assertDoesNotThrow(() -> conversion.get(5, TimeUnit.SECONDS));
                assertEquals(expectedAuthorities, Set.copyOf(authorities));
                assertDoesNotThrow(() -> logout.get(5, TimeUnit.SECONDS));
            } finally {
                finishConversion.countDown();
            }
        }

        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
    }

    @Test
    public void shouldRejectJwtWhenLogoutLocksSessionFirst() throws Exception {
        AuthSessionEntity session = saveSession(null);
        Long sessionId = session.getId();
        String refreshToken = "refresh-token", expectedMessage = "Access token session was revoked";
        saveRefreshToken(session, refreshToken, null);
        Jwt jwt = jwt(session);
        CountDownLatch sessionLocked = new CountDownLatch(1), finishLogout = new CountDownLatch(1);
        AtomicInteger logoutPid = new AtomicInteger(), conversionPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(authSessionRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            logoutPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            sessionLocked.countDown();
            assertTrue(finishLogout.await(10, TimeUnit.SECONDS), "Logout was not released");
            return result;
        }).when(authSessionRepository).findByIdForUpdate(sessionId);
        doAnswer(invocation -> {
            conversionPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return repositoryAnswer.answer(invocation);
        }).when(authSessionRepository).findByIdForShare(sessionId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> logout = executor.submit(() -> authService.logout(refreshToken));
            try {
                assertTrue(sessionLocked.await(5, TimeUnit.SECONDS), "Logout did not lock the session");
                Future<Collection<GrantedAuthority>> conversion =
                        executor.submit(() -> databaseJwtAuthoritiesConverter.convert(jwt));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(conversionPid.get(), logoutPid.get()));
                assertFalse(logout.isDone());
                assertFalse(conversion.isDone());
                finishLogout.countDown();

                assertDoesNotThrow(() -> logout.get(5, TimeUnit.SECONDS));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> conversion.get(5, TimeUnit.SECONDS));
                InvalidBearerTokenException cause = assertInstanceOf(InvalidBearerTokenException.class,
                        failure.getCause());
                assertEquals(expectedMessage, cause.getMessage());
            } finally {
                finishLogout.countDown();
            }
        }

        assertNotNull(authSessionRepository.findById(sessionId).orElseThrow().getRevokedAt());
    }

    @Test
    public void shouldDelayRoleRevocationUntilUserDetailsAreLoaded() throws Exception {
        String username = "user1";
        AppUserEntity user = new AppUserEntity(username, "encoded-password");
        user.addRole(UserRole.CENTER_ADMIN);
        Long userId = appUserRepository.save(user).getId();
        Set<SimpleGrantedAuthority> expectedAuthorities = Set.of(
                new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_CENTER_ADMIN"));
        Set<String> expectedRoles = Set.of("USER");
        CountDownLatch userLocked = new CountDownLatch(1), finishLoading = new CountDownLatch(1);
        AtomicInteger loadingPid = new AtomicInteger(), revocationPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            loadingPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishLoading.await(10, TimeUnit.SECONDS), "User details loading was not released");
            return result;
        }).when(appUserRepository).findByUsernameForShare(username);
        doAnswer(invocation -> {
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<UserDetails> loading = executor.submit(() -> appUserDetailsService.loadUserByUsername(username));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "User details loading did not lock the user");
                Future<?> revocation = executor.submit(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(revocationPid.get(), loadingPid.get()));
                assertFalse(loading.isDone());
                assertFalse(revocation.isDone());
                finishLoading.countDown();

                UserDetails userDetails = assertDoesNotThrow(() -> loading.get(5, TimeUnit.SECONDS));
                assertEquals(expectedAuthorities, Set.copyOf(userDetails.getAuthorities()));
                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
            } finally {
                finishLoading.countDown();
            }
        }

        Set<String> actualRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
        assertEquals(expectedRoles, actualRoles);
    }

    @Test
    public void shouldLoadUpdatedAuthoritiesWhenRoleRevocationLocksUserFirst() throws Exception {
        String username = "user1";
        AppUserEntity user = new AppUserEntity(username, "encoded-password");
        user.addRole(UserRole.CENTER_ADMIN);
        Long userId = appUserRepository.save(user).getId();
        Set<SimpleGrantedAuthority> expectedAuthorities = Set.of(new SimpleGrantedAuthority("ROLE_USER"));
        Set<String> expectedRoles = Set.of("USER");
        CountDownLatch userLocked = new CountDownLatch(1), finishRevocation = new CountDownLatch(1);
        AtomicInteger revocationPid = new AtomicInteger(), loadingPid = new AtomicInteger();
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Object result = repositoryAnswer.answer(invocation);
            revocationPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            userLocked.countDown();
            assertTrue(finishRevocation.await(10, TimeUnit.SECONDS), "Role revocation was not released");
            return result;
        }).when(appUserRepository).findByIdForNoKeyUpdate(userId);
        doAnswer(invocation -> {
            loadingPid.set(jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class));
            return repositoryAnswer.answer(invocation);
        }).when(appUserRepository).findByUsernameForShare(username);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> revocation = executor.submit(() -> userRoleService.removeRole(userId, UserRole.CENTER_ADMIN));
            try {
                assertTrue(userLocked.await(5, TimeUnit.SECONDS), "Role revocation did not lock the user");
                Future<UserDetails> loading = executor.submit(() -> appUserDetailsService.loadUserByUsername(username));
                await().atMost(Duration.ofSeconds(5))
                        .until(() -> isRequestBlockedBy(loadingPid.get(), revocationPid.get()));
                assertFalse(revocation.isDone());
                assertFalse(loading.isDone());
                finishRevocation.countDown();

                assertDoesNotThrow(() -> revocation.get(5, TimeUnit.SECONDS));
                UserDetails userDetails = assertDoesNotThrow(() -> loading.get(5, TimeUnit.SECONDS));
                assertEquals(expectedAuthorities, Set.copyOf(userDetails.getAuthorities()));
            } finally {
                finishRevocation.countDown();
            }
        }

        Set<String> actualRoles = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
        assertEquals(expectedRoles, actualRoles);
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

    private Jwt jwt(AuthSessionEntity session) {
        return Jwt.withTokenValue("access-token")
                .header("alg", "HS256")
                .subject(session.getUser().getId().toString())
                .claim("sessionId", session.getId())
                .build();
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

    private boolean isRequestBlockedBy(int waitingPid, int blockingPid) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, blockingPid, waitingPid));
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
