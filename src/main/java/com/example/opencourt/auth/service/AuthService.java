package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.AccountVersionChangedException;
import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.UsernameAlreadyExistsException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.mapper.AppUserMapper;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    @Value("${app.auth.refresh-token-ttl}")
    private Duration refreshTokenTtl;

    private final AppUserRepository appUserRepository;
    private final AuthSessionRepository authSessionRepository;
    private final AuthRefreshTokenRepository authRefreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final AuthLoginTransaction authLoginTransaction;
    private final AuthRefreshTransaction authRefreshTransaction;
    private final AuthLogoutTransaction authLogoutTransaction;
    private final JwtService jwtService;
    private final AppUserMapper appUserMapper;
    private final RefreshTokenHasher refreshTokenHasher;

    public AuthService(AppUserRepository appUserRepository, AuthSessionRepository authSessionRepository,
                       AuthRefreshTokenRepository authRefreshTokenRepository,
                       PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
                       AuthLoginTransaction authLoginTransaction, AuthRefreshTransaction authRefreshTransaction,
                       AuthLogoutTransaction authLogoutTransaction, JwtService jwtService, AppUserMapper appUserMapper,
                       RefreshTokenHasher refreshTokenHasher) {
        this.appUserRepository = appUserRepository;
        this.authSessionRepository = authSessionRepository;
        this.authRefreshTokenRepository = authRefreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.authLoginTransaction = authLoginTransaction;
        this.authRefreshTransaction = authRefreshTransaction;
        this.authLogoutTransaction = authLogoutTransaction;
        this.jwtService = jwtService;
        this.appUserMapper = appUserMapper;
        this.refreshTokenHasher = refreshTokenHasher;
    }

    @Transactional
    public LoginResponse register(RegisterRequest request) {
        String username = request.username(), password = request.password();
        if (appUserRepository.existsByUsername(username)) {
            throw new UsernameAlreadyExistsException();
        }

        String passwordHash = passwordEncoder.encode(password);
        appUserRepository.insertUserIfAbsent(username, passwordHash)
                .orElseThrow(UsernameAlreadyExistsException::new);
        AppUserEntity appUserEntity = appUserRepository.findByUsername(username).orElseThrow();
        AppUser appUser = appUserMapper.toModel(appUserEntity);

        AuthSessionEntity authSessionEntity = authSessionRepository.save(new AuthSessionEntity(appUserEntity, null));

        String refreshToken = UUID.randomUUID().toString();
        String refreshTokenHash = refreshTokenHasher.sha256(refreshToken);
        authRefreshTokenRepository.save(new AuthRefreshTokenEntity(
                authSessionEntity, refreshTokenHash, Instant.now().plus(refreshTokenTtl)));

        String accessToken = jwtService.generateAccessToken(appUser, authSessionEntity.getId());
        return new LoginResponse(accessToken, refreshToken, "Bearer");
    }

    @Retryable(includes = AccountVersionChangedException.class, maxRetries = 1, delay = 0)
    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
        AppUserDetails userDetails = (AppUserDetails) authentication.getPrincipal();
        String refreshToken = UUID.randomUUID().toString();
        String refreshTokenHash = refreshTokenHasher.sha256(refreshToken);
        String accessToken = authLoginTransaction.issueAccessToken(
                userDetails.getUserId(), userDetails.getVersion(), refreshTokenHash);
        return new LoginResponse(accessToken, refreshToken, "Bearer");
    }

    public LoginResponse refresh(String refreshToken) {
        String tokenHash = refreshTokenHasher.sha256(refreshToken);
        AuthRefreshTokenEntity authRefreshTokenEntity = authRefreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);
        return authRefreshTransaction.refresh(authRefreshTokenEntity.getSession().getId(), tokenHash);
    }

    public void logout(String refreshToken) {
        String tokenHash = refreshTokenHasher.sha256(refreshToken);
        AuthRefreshTokenEntity authRefreshTokenEntity = authRefreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);
        authLogoutTransaction.logout(authRefreshTokenEntity.getSession().getId(), tokenHash);
    }
}
