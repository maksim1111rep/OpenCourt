package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.UsernameAlreadyExistsException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.mapper.AppUserMapper;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthSessionRepository authSessionRepository;

    @Mock
    private AuthRefreshTokenRepository authRefreshTokenRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private AppUserMapper appUserMapper;

    @Mock
    private RefreshTokenHasher refreshTokenHasher;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private AuthLoginTransaction authLoginTransaction;

    @Mock
    private AuthRefreshTransaction authRefreshTransaction;

    @Mock
    private AuthLogoutTransaction authLogoutTransaction;

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "refreshTokenTtl", Duration.ofDays(30));
    }

    @Test
    public void shouldRegisterUserWhenUsernameIsAvailable() {
        String username = "user1";
        String password = "password123";
        String passwordHash = "encoded-password";
        String refreshTokenHash = "refresh-token-hash";
        String accessToken = "access-token";
        RegisterRequest request = new RegisterRequest(username, password);
        Set<UserRole> roles = Set.of(UserRole.USER);
        AppUserEntity savedUser = new AppUserEntity(1L, username, passwordHash, roles);
        AppUser appUser = new AppUser(1L, username, roles);
        AuthSessionEntity savedSession = new AuthSessionEntity(2L, savedUser, null);
        ArgumentCaptor<AuthSessionEntity> sessionCaptor = ArgumentCaptor.forClass(AuthSessionEntity.class);
        ArgumentCaptor<AuthRefreshTokenEntity> tokenCaptor = ArgumentCaptor.forClass(AuthRefreshTokenEntity.class);
        when(passwordEncoder.encode(password)).thenReturn(passwordHash);
        when(appUserRepository.insertUserIfAbsent(username, passwordHash)).thenReturn(Optional.of(1L));
        when(appUserRepository.findByUsername(username)).thenReturn(Optional.of(savedUser));
        when(appUserMapper.toModel(savedUser)).thenReturn(appUser);
        when(authSessionRepository.save(any(AuthSessionEntity.class))).thenReturn(savedSession);
        when(refreshTokenHasher.sha256(anyString())).thenReturn(refreshTokenHash);
        when(jwtService.generateAccessToken(appUser, savedSession.getId())).thenReturn(accessToken);

        LoginResponse response = assertDoesNotThrow(() -> authService.register(request));

        assertEquals(accessToken, response.accessToken());
        assertNotNull(UUID.fromString(response.refreshToken()));
        assertEquals("Bearer", response.tokenType());
        verify(appUserRepository).existsByUsername(username);
        verify(passwordEncoder).encode(password);
        verify(appUserRepository).insertUserIfAbsent(username, passwordHash);
        verify(appUserRepository).findByUsername(username);
        verify(authSessionRepository).save(sessionCaptor.capture());
        assertSame(savedUser, sessionCaptor.getValue().getUser());
        verify(refreshTokenHasher).sha256(response.refreshToken());
        verify(authRefreshTokenRepository).save(tokenCaptor.capture());
        assertSame(savedSession, tokenCaptor.getValue().getSession());
        assertEquals(refreshTokenHash, tokenCaptor.getValue().getTokenHash());
        verify(jwtService).generateAccessToken(appUser, savedSession.getId());
    }

    @Test
    public void shouldRejectRegistrationWhenUsernameAlreadyExists() {
        String username = "user1";
        RegisterRequest request = new RegisterRequest(username, "password123");
        when(appUserRepository.existsByUsername(username)).thenReturn(true);

        assertThrows(UsernameAlreadyExistsException.class, () -> authService.register(request));

        verify(appUserRepository).existsByUsername(username);
        verifyNoMoreInteractions(appUserRepository);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    public void shouldRejectRegistrationWhenUsernameIsInsertedConcurrently() {
        String username = "user1";
        String password = "password123";
        String passwordHash = "encoded-password";
        RegisterRequest request = new RegisterRequest(username, password);
        when(passwordEncoder.encode(password)).thenReturn(passwordHash);
        when(appUserRepository.insertUserIfAbsent(username, passwordHash)).thenReturn(Optional.empty());

        assertThrows(UsernameAlreadyExistsException.class, () -> authService.register(request));

        verify(appUserRepository).existsByUsername(username);
        verify(passwordEncoder).encode(password);
        verify(appUserRepository).insertUserIfAbsent(username, passwordHash);
        verifyNoMoreInteractions(appUserRepository);
        verifyNoInteractions(authSessionRepository, authRefreshTokenRepository, appUserMapper, jwtService,
                refreshTokenHasher);
    }

    @Test
    public void shouldIssueTokensWhenCredentialsAreValid() {
        Long userId = 1L;
        long userVersion = 3L;
        String username = "user1";
        String password = "password123";
        String refreshTokenHash = "refresh-token-hash";
        String accessToken = "access-token";
        LoginRequest request = new LoginRequest(username, password);
        AppUserEntity userEntity = new AppUserEntity(userId, username, "encoded-password", Set.of(UserRole.USER));
        ReflectionTestUtils.setField(userEntity, "version", userVersion);
        AppUserDetails userDetails = new AppUserDetails(userEntity);
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(userDetails, null, List.of());
        ArgumentCaptor<Authentication> authenticationCaptor = ArgumentCaptor.forClass(Authentication.class);
        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authentication);
        when(refreshTokenHasher.sha256(anyString())).thenReturn(refreshTokenHash);
        when(authLoginTransaction.issueAccessToken(userId, userVersion, refreshTokenHash)).thenReturn(accessToken);

        LoginResponse response = assertDoesNotThrow(() -> authService.login(request));

        assertEquals(accessToken, response.accessToken());
        assertDoesNotThrow(() -> UUID.fromString(response.refreshToken()));
        assertEquals("Bearer", response.tokenType());
        verify(authenticationManager).authenticate(authenticationCaptor.capture());
        assertEquals(username, authenticationCaptor.getValue().getPrincipal());
        assertEquals(password, authenticationCaptor.getValue().getCredentials());
        verify(refreshTokenHasher).sha256(response.refreshToken());
        verify(authLoginTransaction).issueAccessToken(userId, userVersion, refreshTokenHash);
    }

    @Test
    public void shouldRejectLoginWhenCredentialsAreInvalid() {
        String username = "user1";
        String password = "wrong-password";
        LoginRequest request = new LoginRequest(username, password);
        ArgumentCaptor<Authentication> authenticationCaptor = ArgumentCaptor.forClass(Authentication.class);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(BadCredentialsException.class, () -> authService.login(request));

        verify(authenticationManager).authenticate(authenticationCaptor.capture());
        assertEquals(username, authenticationCaptor.getValue().getPrincipal());
        assertEquals(password, authenticationCaptor.getValue().getCredentials());
        verifyNoInteractions(authLoginTransaction, refreshTokenHasher);
    }

    @Test
    public void shouldDelegateRefreshWhenTokenExists() {
        String refreshToken = "refresh-token";
        String tokenHash = "token-hash";
        Long sessionId = 2L;
        AppUserEntity user = new AppUserEntity(1L, "user1", "encoded-password", Set.of(UserRole.USER));
        AuthSessionEntity session = new AuthSessionEntity(sessionId, user, null);
        Instant expiresAt = Instant.now().plusSeconds(60);
        AuthRefreshTokenEntity savedToken = new AuthRefreshTokenEntity(session, tokenHash, expiresAt);
        LoginResponse expectedResponse = new LoginResponse("access-token", "new-refresh-token", "Bearer");
        when(refreshTokenHasher.sha256(refreshToken)).thenReturn(tokenHash);
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(savedToken));
        when(authRefreshTransaction.refresh(sessionId, tokenHash)).thenReturn(expectedResponse);

        LoginResponse response = assertDoesNotThrow(() -> authService.refresh(refreshToken));

        assertEquals(expectedResponse, response);
        verify(authRefreshTokenRepository).findByTokenHash(tokenHash);
        verifyNoMoreInteractions(authRefreshTokenRepository);
        verify(authRefreshTransaction).refresh(sessionId, tokenHash);
        verifyNoInteractions(appUserRepository, authSessionRepository, jwtService, appUserMapper, passwordEncoder);
    }

    @Test
    public void shouldRejectRefreshWhenTokenDoesNotExist() {
        String refreshToken = "unknown-token";
        String tokenHash = "unknown-hash";
        when(refreshTokenHasher.sha256(refreshToken)).thenReturn(tokenHash);
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.empty());

        assertThrows(InvalidRefreshTokenException.class, () -> authService.refresh(refreshToken));

        verify(authRefreshTokenRepository).findByTokenHash(tokenHash);
        verifyNoMoreInteractions(authRefreshTokenRepository);
        verifyNoInteractions(authRefreshTransaction, authSessionRepository, appUserRepository, jwtService,
                appUserMapper, passwordEncoder);
    }

    @Test
    public void shouldDelegateLogoutWhenTokenExists() {
        String refreshToken = "refresh-token";
        String tokenHash = "token-hash";
        Long sessionId = 2L;
        AppUserEntity user = new AppUserEntity(1L, "user1", "encoded-password", Set.of(UserRole.USER));
        AuthSessionEntity session = new AuthSessionEntity(sessionId, user, null);
        AuthRefreshTokenEntity savedToken =
                new AuthRefreshTokenEntity(session, tokenHash, Instant.now().plusSeconds(3600));
        when(refreshTokenHasher.sha256(refreshToken)).thenReturn(tokenHash);
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(savedToken));

        assertDoesNotThrow(() -> authService.logout(refreshToken));

        verify(refreshTokenHasher).sha256(refreshToken);
        verify(authRefreshTokenRepository).findByTokenHash(tokenHash);
        verifyNoMoreInteractions(authRefreshTokenRepository);
        verify(authLogoutTransaction).logout(sessionId, tokenHash);
        verifyNoInteractions(authSessionRepository, appUserRepository, jwtService, appUserMapper, passwordEncoder);
    }

    @Test
    public void shouldRejectLogoutWhenTokenDoesNotExist() {
        String refreshToken = "unknown-token";
        String tokenHash = "unknown-hash";
        when(refreshTokenHasher.sha256(refreshToken)).thenReturn(tokenHash);
        when(authRefreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.empty());

        assertThrows(InvalidRefreshTokenException.class, () -> authService.logout(refreshToken));

        verify(authRefreshTokenRepository).findByTokenHash(tokenHash);
        verifyNoMoreInteractions(authRefreshTokenRepository);
        verifyNoInteractions(authLogoutTransaction, authSessionRepository, appUserRepository, jwtService,
                appUserMapper, passwordEncoder);
    }
}
