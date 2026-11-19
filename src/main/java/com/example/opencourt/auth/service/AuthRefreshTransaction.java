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
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class AuthRefreshTransaction {

    @Value("${app.auth.refresh-token-ttl}")
    private Duration refreshTokenTtl;

    private final RefreshTokenHasher refreshTokenHasher;
    private final JwtService jwtService;
    private final AppUserMapper appUserMapper;
    private final AuthSessionRepository authSessionRepository;
    private final AuthRefreshTokenRepository authRefreshTokenRepository;


    public AuthRefreshTransaction(RefreshTokenHasher refreshTokenHasher, JwtService jwtService,
                                  AppUserMapper appUserMapper, AuthSessionRepository authSessionRepository,
                                  AuthRefreshTokenRepository authRefreshTokenRepository) {
        this.refreshTokenHasher = refreshTokenHasher;
        this.jwtService = jwtService;
        this.appUserMapper = appUserMapper;
        this.authSessionRepository = authSessionRepository;
        this.authRefreshTokenRepository = authRefreshTokenRepository;
    }

    @Transactional(noRollbackFor = {InvalidRefreshTokenException.class, ReusedRefreshTokenException.class})
    public LoginResponse refresh(Long sessionId, String tokenHash) {
        AuthSessionEntity authSession = authSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(InvalidRefreshTokenException::new);
        if (authSession.getRevokedAt() != null) {
            throw new InvalidRefreshTokenException();
        }
        AuthRefreshTokenEntity authRefreshToken = authRefreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);
        if (authRefreshToken.getUsedAt() != null) {
            authSession.setRevokedAt(Instant.now());
            throw new ReusedRefreshTokenException();
        }
        if (!authRefreshToken.getExpiresAt().isAfter(Instant.now())) {
            authSession.setRevokedAt(Instant.now());
            throw new InvalidRefreshTokenException();
        }
        authRefreshToken.setUsedAt(Instant.now());
        String newRefreshToken = UUID.randomUUID().toString();
        String newTokenHash = refreshTokenHasher.sha256(newRefreshToken);
        AuthRefreshTokenEntity newAuthRefreshToken =
                new AuthRefreshTokenEntity(authSession, newTokenHash, Instant.now().plus(refreshTokenTtl));
        authRefreshTokenRepository.save(newAuthRefreshToken);
        AppUserEntity appUserEntity = authSession.getUser();
        AppUser appUser = appUserMapper.toModel(appUserEntity);
        String accessToken = jwtService.generateAccessToken(appUser, authSession.getId());
        return new LoginResponse(accessToken, newRefreshToken, "Bearer");
    }
}
