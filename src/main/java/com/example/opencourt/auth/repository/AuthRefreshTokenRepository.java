package com.example.opencourt.auth.repository;

import com.example.opencourt.auth.persistence.AuthRefreshTokenEntity;
import org.springframework.data.repository.CrudRepository;

public interface AuthRefreshTokenRepository extends CrudRepository<AuthRefreshTokenEntity, Long> {
}
