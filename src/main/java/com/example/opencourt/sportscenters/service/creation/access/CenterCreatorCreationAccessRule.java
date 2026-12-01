package com.example.opencourt.sportscenters.service.creation.access;

import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.stereotype.Component;

@Component
public class CenterCreatorCreationAccessRule implements SportsCenterCreationAccessRule {

    @Override
    public boolean allows(AppUserEntity user) {
        return user.getRoles().contains(UserRole.CENTER_CREATOR);
    }
}
