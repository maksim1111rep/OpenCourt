package com.example.opencourt.user.service.rolecleanup;

import com.example.opencourt.user.model.UserRole;

public interface UserRoleCleanupStrategy {

    UserRole role();

    void cleanup(Long userId);
}
