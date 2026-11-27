package com.example.opencourt.auth.service;

import com.example.opencourt.auth.exception.AccountVersionChangedException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.mapper.AppUserMapper;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class AuthLoginTransaction {

    @Value("${app.auth.refresh-token-ttl}")
    private Duration refreshTokenTtl;

    private final AppUserRepository appUserRepository;
    private final AuthSessionRepository authSessionRepository;
    private final AuthRefreshTokenRepository authRefreshTokenRepository;
    private final AppUserMapper appUserMapper;
    private final JwtService jwtService;

    public AuthLoginTransaction(AppUserRepository appUserRepository, AuthSessionRepository authSessionRepository,
                                AuthRefreshTokenRepository authRefreshTokenRepository, AppUserMapper appUserMapper,
                                JwtService jwtService) {
        this.appUserRepository = appUserRepository;
        this.authSessionRepository = authSessionRepository;
        this.authRefreshTokenRepository = authRefreshTokenRepository;
        this.appUserMapper = appUserMapper;
        this.jwtService = jwtService;
    }

    @Transactional
    public String issueAccessToken(Long userId, long userVersion, String refreshTokenHash) {
        AppUserEntity userEntity = appUserRepository.findByIdForShare(userId)
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));
        if (userEntity.getVersion() != userVersion) {
            throw new AccountVersionChangedException();
        }
        AppUser user = appUserMapper.toModel(userEntity);

        AuthSessionEntity session = authSessionRepository.save(new AuthSessionEntity(userEntity, null));
        authRefreshTokenRepository.save(new AuthRefreshTokenEntity(
                session, refreshTokenHash, Instant.now().plus(refreshTokenTtl)));
        return jwtService.generateAccessToken(user, session.getId());
    }
}
