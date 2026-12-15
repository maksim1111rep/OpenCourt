package com.example.opencourt.user.model;

import com.example.opencourt.user.persistence.AppUserEntity;

import java.util.Optional;

public record LockedPair(Optional<AppUserEntity> requestingUser, Optional<AppUserEntity> targetUser) {
}
