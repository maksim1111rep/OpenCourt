package com.example.opencourt.auth.service;

import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.model.UserRole;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JwtServiceTest {

    @Test
    public void shouldIssueSignedAccessTokenWithUserSessionIssuerAndConfiguredLifetime() {
        Long userId = 5_000_000_000L;
        Long sessionId = 6_000_000_000L;
        String expectedSubject = "5000000000";
        String expectedIssuer = "test-issuer";
        Duration expectedLifetime = Duration.ofMinutes(15);
        AppUser user = new AppUser(userId, "user1", Set.of(UserRole.USER));
        SecretKey secretKey = new SecretKeySpec(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII), "HmacSHA256");
        JwtService jwtService = new JwtService(new NimbusJwtEncoder(new ImmutableSecret<>(secretKey)));
        ReflectionTestUtils.setField(jwtService, "issuer", expectedIssuer);
        ReflectionTestUtils.setField(jwtService, "accessTokenTtl", expectedLifetime);

        Instant beforeIssuing = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String accessToken = assertDoesNotThrow(() -> jwtService.generateAccessToken(user, sessionId));
        Instant afterIssuing = Instant.now();

        SignedJWT jwt = assertDoesNotThrow(() -> SignedJWT.parse(accessToken));
        assertEquals(JWSAlgorithm.HS256, jwt.getHeader().getAlgorithm());
        assertTrue(assertDoesNotThrow(() -> jwt.verify(new MACVerifier(secretKey))));
        JWTClaimsSet claims = assertDoesNotThrow(jwt::getJWTClaimsSet);
        assertEquals(expectedSubject, claims.getSubject());
        assertEquals(sessionId, assertDoesNotThrow(() -> claims.getLongClaim("sessionId")));
        assertEquals(expectedIssuer, claims.getIssuer());
        Instant issuedAt = claims.getIssueTime().toInstant();
        Instant expiresAt = claims.getExpirationTime().toInstant();
        assertFalse(issuedAt.isBefore(beforeIssuing));
        assertFalse(issuedAt.isAfter(afterIssuing));
        assertEquals(expectedLifetime, Duration.between(issuedAt, expiresAt));
    }
}
