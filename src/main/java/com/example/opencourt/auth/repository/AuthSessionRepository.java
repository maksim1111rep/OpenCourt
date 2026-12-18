package com.example.opencourt.auth.repository;

import com.example.opencourt.auth.persistence.AuthSessionEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AuthSessionRepository extends CrudRepository<AuthSessionEntity, Long> {
    @Query(value = "SELECT * FROM auth_sessions WHERE id = :id FOR SHARE", nativeQuery = true)
    Optional<AuthSessionEntity> findByIdForShare(@Param("id") Long id);

    @Query(value = "SELECT * FROM auth_sessions WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<AuthSessionEntity> findByIdForUpdate(@Param("id") Long id);
}
