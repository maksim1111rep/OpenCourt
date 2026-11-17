package com.example.opencourt.auth.service;

import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.UsernameAlreadyExistsException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.mapper.AppUserMapper;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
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
    private final JwtService jwtService;
    private final AppUserMapper appUserMapper;
    private final RefreshTokenHasher refreshTokenHasher;

    public AuthService(AppUserRepository appUserRepository, AuthSessionRepository authSessionRepository,
                       AuthRefreshTokenRepository authRefreshTokenRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       AppUserMapper appUserMapper, RefreshTokenHasher refreshTokenHasher) {
        this.appUserRepository = appUserRepository;
        this.authSessionRepository = authSessionRepository;
        this.authRefreshTokenRepository = authRefreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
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
}
