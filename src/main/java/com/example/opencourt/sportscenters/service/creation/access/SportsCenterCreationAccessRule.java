package com.example.opencourt.sportscenters.service.creation.access;

import com.example.opencourt.user.persistence.AppUserEntity;

public interface SportsCenterCreationAccessRule {

    boolean allows(AppUserEntity user);
}
