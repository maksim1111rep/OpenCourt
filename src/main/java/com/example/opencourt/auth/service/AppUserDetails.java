package com.example.opencourt.auth.service;

import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.ArrayList;
import java.util.List;

final class AppUserDetails extends User {

    private final Long userId;
    private final long version;

    AppUserDetails(AppUserEntity user) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (UserRole role : user.getRoles()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        }
        super(user.getUsername(), user.getPasswordHash(), authorities);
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
