package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.UsernameAlreadyExistsException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.AppUserRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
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

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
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
        jdbcTemplate.execute("TRUNCATE TABLE auth_refresh_tokens, app_users, auth_sessions");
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
        assertEquals(UserRole.USER, savedUser.getRole());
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
}
