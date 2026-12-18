package com.example.opencourt.auth.service;

import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.ReusedRefreshTokenException;
import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthRefreshTokenRepository;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuthLogoutTransaction {

    private final AuthSessionRepository authSessionRepository;
    private final AuthRefreshTokenRepository authRefreshTokenRepository;

    public AuthLogoutTransaction(AuthSessionRepository authSessionRepository,
                                 AuthRefreshTokenRepository authRefreshTokenRepository) {
        this.authSessionRepository = authSessionRepository;
        this.authRefreshTokenRepository = authRefreshTokenRepository;
    }

    @Transactional(noRollbackFor = {InvalidRefreshTokenException.class, ReusedRefreshTokenException.class})
    public void logout(Long sessionId, String tokenHash) {
        AuthSessionEntity authSession = authSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(InvalidRefreshTokenException::new);
        if (authSession.getRevokedAt() != null) {
            throw new InvalidRefreshTokenException();
        }
        AuthRefreshTokenEntity authRefreshToken = authRefreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);
        Instant now = Instant.now();
        if (authRefreshToken.getUsedAt() != null) {
            authSession.setRevokedAt(now);
            throw new ReusedRefreshTokenException();
        }
        if (!authRefreshToken.getExpiresAt().isAfter(now)) {
            authSession.setRevokedAt(now);
            throw new InvalidRefreshTokenException();
        }
        authRefreshToken.setUsedAt(now);
        authSession.setRevokedAt(now);
    }
}
