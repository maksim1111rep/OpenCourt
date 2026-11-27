package com.example.opencourt.user.service;

import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRoleService {

    private final AppUserRepository appUserRepository;

    public UserRoleService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Transactional
    public void addRole(Long userId, UserRole role) {
        if (role == UserRole.HEAD_ADMIN) {
            throw new RoleNotAssignableException(role);
        }
        AppUserEntity user = appUserRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));
        user.addRole(role);
    }
}
