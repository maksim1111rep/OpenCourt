package com.example.opencourt.auth.repository;

import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface AuthRefreshTokenRepository extends CrudRepository<AuthRefreshTokenEntity, Long> {

    Optional<AuthRefreshTokenEntity> findByTokenHash(String tokenHash);
}
