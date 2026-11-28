package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
public class SportsCenterCreationTransaction {

    private final AppUserRepository appUserRepository;
    private final SportsCenterRepository sportsCenterRepository;
    private final SportsCenterMapper sportsCenterMapper;

    public SportsCenterCreationTransaction(AppUserRepository appUserRepository,
                                          SportsCenterRepository sportsCenterRepository,
                                          SportsCenterMapper sportsCenterMapper) {
        this.appUserRepository = appUserRepository;
        this.sportsCenterRepository = sportsCenterRepository;
        this.sportsCenterMapper = sportsCenterMapper;
    }

    @Transactional
    public SportsCenter create(SportsCenter sportsCenter) {
        AppUserEntity user = appUserRepository.findByIdForShare(sportsCenter.ownerId())
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        Set<UserRole> roles = user.getRoles();
        if (!roles.contains(UserRole.CENTER_CREATOR) && !roles.contains(UserRole.HEAD_ADMIN)) {
            throw new AccessDeniedException("User does not have permission to create a sports center");
        }

        SportsCenterEntity sportsCenterEntity = sportsCenterMapper.toEntity(sportsCenter);
        sportsCenterRepository.save(sportsCenterEntity);
        return sportsCenterMapper.toModel(sportsCenterEntity);
    }
}
