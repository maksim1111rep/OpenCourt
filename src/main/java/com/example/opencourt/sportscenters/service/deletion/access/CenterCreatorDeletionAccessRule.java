package com.example.opencourt.sportscenters.service.deletion.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.stereotype.Component;

@Component
public class CenterCreatorDeletionAccessRule implements SportsCenterDeletionAccessRule {

    @Override
    public boolean allows(AppUserEntity user, SportsCenterEntity sportsCenter) {
        return user.getRoles().contains(UserRole.CENTER_CREATOR) && user.getId().equals(sportsCenter.getOwnerId());
    }
}
