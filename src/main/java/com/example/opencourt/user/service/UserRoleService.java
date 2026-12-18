package com.example.opencourt.user.service;

import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.RoleNotRevocableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import com.example.opencourt.user.service.rolecleanup.UserRoleCleanupStrategy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class UserRoleService {

    private final AppUserRepository appUserRepository;
    private final Map<UserRole, UserRoleCleanupStrategy> cleanupStrategies;

    public UserRoleService(AppUserRepository appUserRepository, List<UserRoleCleanupStrategy> cleanupStrategies) {
        this.appUserRepository = appUserRepository;
        this.cleanupStrategies = cleanupStrategies.stream()
                .collect(Collectors.toUnmodifiableMap(UserRoleCleanupStrategy::role, strategy -> strategy));
    }

    @Transactional
    public void addRole(Long userId, UserRole role) {
        if (role == UserRole.HEAD_ADMIN) {
            throw new RoleNotAssignableException(role);
        }
        AppUserEntity user = appUserRepository.findByIdForNoKeyUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));
        user.addRole(role);
    }

    @Transactional
    public void removeRole(Long userId, UserRole role) {
        if (role == UserRole.USER || role == UserRole.HEAD_ADMIN) {
            throw new RoleNotRevocableException(role);
        }
        AppUserEntity user = appUserRepository.findByIdForNoKeyUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));
        UserRoleCleanupStrategy strategy = cleanupStrategies.get(role);
        if (strategy == null) {
            throw new IllegalStateException("No role cleanup strategy found for role: " + role);
        }
        strategy.cleanup(userId);
        user.removeRole(role);
    }
}
