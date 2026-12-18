package com.example.opencourt.user.service.rolecleanup;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.user.model.UserRole;
import org.springframework.stereotype.Component;

@Component
public class CenterAdminRoleCleanupStrategy implements UserRoleCleanupStrategy {

    private final SportsCenterRepository sportsCenterRepository;

    public CenterAdminRoleCleanupStrategy(SportsCenterRepository sportsCenterRepository) {
        this.sportsCenterRepository = sportsCenterRepository;
    }

    @Override
    public UserRole role() {
        return UserRole.CENTER_ADMIN;
    }

    @Override
    public void cleanup(Long userId) {
        for (SportsCenterEntity sportsCenter : sportsCenterRepository.findAllByAdminIdForUpdate(userId)) {
            sportsCenter.removeAdmin(userId);
        }
    }
}
