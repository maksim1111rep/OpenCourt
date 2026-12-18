package com.example.opencourt.auth.persistence;

import com.example.opencourt.user.persistence.AppUserEntity;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "auth_sessions")
public class AuthSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private AppUserEntity user;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public AuthSessionEntity() {}

    public AuthSessionEntity(Long id, AppUserEntity user, Instant revokedAt) {
        this.id = id;
        this.user = user;
        this.revokedAt = revokedAt;
    }

    public AuthSessionEntity(AppUserEntity user, Instant revokedAt) {
        this.user = user;
        this.revokedAt = revokedAt;
    }

    public Long getId() {
        return id;
    }

    public AppUserEntity getUser() {
        return user;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant newRevokedAt) {
        this.revokedAt = newRevokedAt;
    }
}
