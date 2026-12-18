package com.example.opencourt.sportscenters.service.admins.query.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.persistence.AppUserEntity;

public interface SportsCenterAdminsReadAccessRule {

    boolean allows(AppUserEntity requestingUser, SportsCenterEntity sportsCenter);
}
