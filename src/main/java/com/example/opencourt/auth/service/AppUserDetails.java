package com.example.opencourt.auth.service;

import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;

final class AppUserDetails extends User {

    private final Long userId;
    private final long version;

    AppUserDetails(AppUserEntity user) {
        super(user.getUsername(), user.getPasswordHash(),
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        this.userId = user.getId();
        this.version = user.getVersion();
    }

    Long getUserId() {
        return userId;
    }

    long getVersion() {
        return version;
    }
}
