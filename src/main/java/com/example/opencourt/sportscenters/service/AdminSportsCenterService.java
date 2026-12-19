package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.response.AdminSportsCenterResponse;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.mapper.PendingSportsCenterMapper;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AdminSportsCenterService {
    private final SportsCenterRepository sportsCenterRepository;
    private final PendingSportsCenterMapper pendingSportsCenterMapper;
    private final AppUserRepository appUserRepository;
    private final SportsCenterMapper sportsCenterMapper;

    public AdminSportsCenterService(SportsCenterRepository sportsCenterRepository,
                                   PendingSportsCenterMapper pendingSportsCenterMapper,
                                   AppUserRepository appUserRepository, SportsCenterMapper sportsCenterMapper) {
        this.sportsCenterRepository = sportsCenterRepository;
        this.pendingSportsCenterMapper = pendingSportsCenterMapper;
        this.appUserRepository = appUserRepository;
        this.sportsCenterMapper = sportsCenterMapper;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public Page<PendingSportsCenterResponse> getPendingCenters(int pageNumber, int pageSize) {
        Pageable pageable = PageRequest.of(
                pageNumber, pageSize, Sort.by("name", "id").ascending());
        Page<SportsCenterEntity> page = sportsCenterRepository.findAllByApprovedFalse(pageable);
        return page.map(pendingSportsCenterMapper::toResponse);
    }

    @Transactional
    public AdminSportsCenterResponse get(UUID sportsCenterId) {
        SportsCenterEntity sportsCenterEntity = sportsCenterRepository.findByIdForShare(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));
        SportsCenter sportsCenter = sportsCenterMapper.toModel(sportsCenterEntity);
        return new AdminSportsCenterResponse(sportsCenter);
    }

    @Transactional
    public void approve(UUID sportsCenterId, Long expectedVersion, Long userId) {
        AppUserEntity user = appUserRepository.findByIdForShare(userId)
                .orElseThrow(() -> new AccessDeniedException("User was not found"));
        if (!user.getRoles().contains(UserRole.HEAD_ADMIN)) {
            throw new AccessDeniedException("User does not have permission to approve a sports center");
        }

        SportsCenterEntity sportsCenter = sportsCenterRepository.findByIdForUpdate(sportsCenterId)
                .orElseThrow(() -> new SportsCenterNotFoundException(sportsCenterId));
        if (expectedVersion == null) {
            throw new SportsCenterVersionRequiredException();
        }
        if (!expectedVersion.equals(sportsCenter.getVersion())) {
            throw new SportsCenterVersionConflictException();
        }
        if (sportsCenter.isApproved()) {
            return;
        }
        sportsCenter.approve();
    }
}
