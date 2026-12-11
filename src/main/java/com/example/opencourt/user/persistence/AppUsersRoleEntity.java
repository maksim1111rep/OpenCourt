package com.example.opencourt.user.persistence;

import com.example.opencourt.user.model.UserRole;
import jakarta.persistence.*;

@Entity
@Table(name = "app_users_role")
public class AppUsersRoleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private UserRole role;

    public AppUsersRoleEntity() {
    }

    public Long getUserId() {
        return userId;
    }

    public UserRole getRole() {
        return role;
    }
}
