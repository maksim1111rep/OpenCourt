package com.example.opencourt.user.mapper;

import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.model.AppUser;
import org.springframework.stereotype.Component;

@Component
public class AppUserMapper {

    public AppUser toModel(AppUserEntity entity) {
        return new AppUser(entity.getId(), entity.getUsername(), entity.getRoles());
    }
}
