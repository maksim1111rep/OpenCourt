package com.example.opencourt.sportscenters.service.patch.access;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class SportsCenterPatchAccessPrecheck {

    private final AppUserRepository appUserRepository;
    private final SportsCenterRepository sportsCenterRepository;
    private final List<SportsCenterPatchAccessRule> accessRules;

    public SportsCenterPatchAccessPrecheck(AppUserRepository appUserRepository,
                                          SportsCenterRepository sportsCenterRepository,
                                          List<SportsCenterPatchAccessRule> accessRules) {
        this.appUserRepository = appUserRepository;
        this.sportsCenterRepository = sportsCenterRepository;
        this.accessRules = accessRules;
    }

    @Transactional(readOnly = true)
    public void check(UUID sportsCenterId, Long userId) {
        AppUserEntity user = appUserRepository.findById(userId)
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        SportsCenterEntity sportsCenter = sportsCenterRepository.findById(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));
        if (accessRules.stream().noneMatch(rule -> rule.allows(user, sportsCenter))) {
            throw new AccessDeniedException("User is not an owner or an assigned administrator of the sports center");
        }
    }
}
