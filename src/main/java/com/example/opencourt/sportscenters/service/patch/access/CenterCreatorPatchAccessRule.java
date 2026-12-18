package com.example.opencourt.sportscenters.service.patch.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.stereotype.Component;

@Component
public class CenterCreatorPatchAccessRule implements SportsCenterPatchAccessRule {

    @Override
    public boolean allows(AppUserEntity user, SportsCenterEntity sportsCenter) {
        return user.getRoles().contains(UserRole.CENTER_CREATOR) && user.getId().equals(sportsCenter.getOwnerId());
    }
}
