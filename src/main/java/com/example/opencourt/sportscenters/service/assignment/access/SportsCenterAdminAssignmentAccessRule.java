package com.example.opencourt.sportscenters.service.assignment.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.persistence.AppUserEntity;

public interface SportsCenterAdminAssignmentAccessRule {

    boolean allows(AppUserEntity requestingUser, SportsCenterEntity sportsCenter);
}
