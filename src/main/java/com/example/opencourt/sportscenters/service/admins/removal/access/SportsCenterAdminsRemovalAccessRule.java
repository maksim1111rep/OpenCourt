package com.example.opencourt.sportscenters.service.admins.removal.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.persistence.AppUserEntity;

public interface SportsCenterAdminsRemovalAccessRule {

    boolean allows(AppUserEntity requestingUser, SportsCenterEntity sportsCenter);
}
