package com.example.opencourt.auth.service;

import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.user.AppUserRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Component
public class DatabaseJwtAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final AppUserRepository appUserRepository;
    private final AuthSessionRepository authSessionRepository;

    public DatabaseJwtAuthoritiesConverter(AppUserRepository appUserRepository,
                                           AuthSessionRepository authSessionRepository) {
        this.appUserRepository = appUserRepository;
        this.authSessionRepository = authSessionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        String sessionIdString = jwt.getClaimAsString("sessionId");
        Long sessionId;
        try {
            sessionId = Long.parseLong(sessionIdString);
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException("Access token session ID must be an integer");
        }

        String stringUserId = jwt.getSubject();
        Long userId;
        try {
            userId = Long.parseLong(stringUserId);
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException("Invalid access token subject - subject is must be a number");
        }

        AppUserEntity appUserEntity = appUserRepository.findById(userId).orElseThrow(
                () -> new InvalidBearerTokenException("Invalid access token subject - subject isn't found"));
        AuthSessionEntity authSessionEntity = authSessionRepository.findById(sessionId).orElseThrow(
                () -> new InvalidBearerTokenException("Access token session was not found"));

        if (authSessionEntity.getRevokedAt() != null) {
            throw new InvalidBearerTokenException("Access token session was revoked");
        }
        if (!authSessionEntity.getUser().getId().equals(appUserEntity.getId())) {
            throw new InvalidBearerTokenException("Access token session does not belong to the user");
        }

        List<GrantedAuthority> authorities = new ArrayList<>();
        for (UserRole role : appUserEntity.getRoles()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        }
        return authorities;
    }
}
