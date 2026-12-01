package com.example.opencourt.sportscenters.service.patch.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.user.persistence.AppUserEntity;

public interface SportsCenterPatchAccessRule {

    boolean allows(AppUserEntity user, SportsCenterEntity sportsCenter);
}
