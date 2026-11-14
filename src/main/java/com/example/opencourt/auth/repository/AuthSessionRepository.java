package com.example.opencourt.auth.repository;

import com.example.opencourt.auth.persistence.AuthSessionEntity;
import org.springframework.data.repository.CrudRepository;

public interface AuthSessionRepository extends CrudRepository<AuthSessionEntity, Long> {
}
