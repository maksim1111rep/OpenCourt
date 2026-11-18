package com.example.opencourt.user.persistence;

import com.example.opencourt.user.model.UserRole;
import jakarta.persistence.*;


@Entity
@Table(name = "app_users")
public class AppUserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String username;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role;

    @Version
    private long version;

    public AppUserEntity() {}

    public AppUserEntity(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = UserRole.USER;
    }

    public AppUserEntity(Long id, String username, String passwordHash, UserRole role) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public long getVersion() {
        return version;
    }
}
