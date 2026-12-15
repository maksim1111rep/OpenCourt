package com.example.opencourt.sportscenters.service.admins.query;

import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.mapper.AppUserResponseAssembler;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.persistence.AppUsersRoleEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.repository.AppUsersRoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class SportsCenterAdminsReader {

    private final AppUserRepository appUserRepository;
    private final AppUsersRoleRepository appUsersRoleRepository;
    private final AppUserResponseAssembler appUserResponseAssembler;

    public SportsCenterAdminsReader(AppUserRepository appUserRepository,
                                    AppUsersRoleRepository appUsersRoleRepository,
                                    AppUserResponseAssembler appUserResponseAssembler) {
        this.appUserRepository = appUserRepository;
        this.appUsersRoleRepository = appUsersRoleRepository;
        this.appUserResponseAssembler = appUserResponseAssembler;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Page<AppUserResponse> read(Integer pageNumber, Integer pageSize, UUID sportsCenterId) {
        PageRequest pageRequest = PageRequest.of(pageNumber, pageSize, Sort.unsorted());
        Page<AppUserEntity> adminPage = appUserRepository.findAllAdminsBySportsCenterId(sportsCenterId, pageRequest);
        List<Long> adminIds = adminPage.getContent().stream().map(AppUserEntity::getId).toList();
        if (adminIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageRequest, adminPage.getTotalElements());
        }
        List<AppUsersRoleEntity> adminUsersRoles = appUsersRoleRepository.findAllRolesByUserIds(adminIds);
        return appUserResponseAssembler.toPage(adminPage, adminUsersRoles);
    }
}
