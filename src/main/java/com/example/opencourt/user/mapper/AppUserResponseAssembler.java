package com.example.opencourt.user.mapper;

import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.persistence.AppUsersRoleEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class AppUserResponseAssembler {

    public Page<AppUserResponse> toPage(Page<AppUserEntity> users, List<AppUsersRoleEntity> roles) {
        Map<Long, Set<UserRole>> rolesById = new HashMap<>(roles.size());
        for (AppUsersRoleEntity usersRole : roles) {
            rolesById.computeIfAbsent(usersRole.getUserId(), (id) -> new HashSet<>()).add(usersRole.getRole());
        }
        List<AppUserResponse> appUserResponses = new ArrayList<>();
        for (AppUserEntity appUser : users) {
            if (!rolesById.containsKey(appUser.getId())) {
                appUserResponses.add(new AppUserResponse(appUser.getId(), appUser.getUsername(), Set.of()));
            } else {
                Long id = appUser.getId();
                appUserResponses.add(new AppUserResponse(id, appUser.getUsername(), rolesById.get(id)));
            }
        }
        return new PageImpl<>(appUserResponses, users.getPageable(), users.getTotalElements());
    }
}
