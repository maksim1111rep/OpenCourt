package com.example.opencourt.user.locking;

import com.example.opencourt.user.model.LockedPair;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Component
public class AppUserLocker {

    private final AppUserRepository appUserRepository;

    public AppUserLocker(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public LockedPair lockPairForNoKeyUpdate(Long requestingUserId, Long targetUserId) {
        if (requestingUserId.equals(targetUserId)) {
            Optional<AppUserEntity> userEntity = appUserRepository.findByIdForNoKeyUpdate(requestingUserId);
            return new LockedPair(userEntity, userEntity);
        }
        if (requestingUserId < targetUserId) {
            Optional<AppUserEntity> optionalRequestingUser = appUserRepository.findByIdForNoKeyUpdate(requestingUserId);
            Optional<AppUserEntity> optionalTargetUser = appUserRepository.findByIdForNoKeyUpdate(targetUserId);
            return new LockedPair(optionalRequestingUser, optionalTargetUser);
        }
        Optional<AppUserEntity> optionalTargetUser = appUserRepository.findByIdForNoKeyUpdate(targetUserId);
        Optional<AppUserEntity> optionalRequestingUser = appUserRepository.findByIdForNoKeyUpdate(requestingUserId);
        return new LockedPair(optionalRequestingUser, optionalTargetUser);
    }
}
