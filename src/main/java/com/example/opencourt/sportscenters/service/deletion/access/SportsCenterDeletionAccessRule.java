package com.example.opencourt.sportscenters.service.deletion.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.persistence.AppUserEntity;

public interface SportsCenterDeletionAccessRule {

    boolean allows(AppUserEntity user, SportsCenterEntity sportsCenter);
}
