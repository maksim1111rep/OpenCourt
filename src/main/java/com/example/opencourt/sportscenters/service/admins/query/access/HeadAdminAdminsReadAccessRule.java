package com.example.opencourt.sportscenters.service.admins.query.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.stereotype.Component;

@Component
public class HeadAdminAdminsReadAccessRule implements SportsCenterAdminsReadAccessRule {

    @Override
    public boolean allows(AppUserEntity requestingUser, SportsCenterEntity sportsCenter) {
        return requestingUser.getRoles().contains(UserRole.HEAD_ADMIN);
    }
}
