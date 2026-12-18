package com.example.opencourt.sportscenters.service.assignment.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.stereotype.Component;

@Component
public class CenterCreatorAssignmentAccessRule implements SportsCenterAdminAssignmentAccessRule {

    @Override
    public boolean allows(AppUserEntity requestingUser, SportsCenterEntity sportsCenter) {
        return requestingUser.getRoles().contains(UserRole.CENTER_CREATOR)
                && requestingUser.getId().equals(sportsCenter.getOwnerId());
    }
}
