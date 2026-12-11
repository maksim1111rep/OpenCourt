package com.example.opencourt.user.mapper;

import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.persistence.AppUsersRoleEntity;
import org.hibernate.Hibernate;
import org.hibernate.collection.spi.PersistentSet;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppUserResponseAssemblerTest {

    private final AppUserResponseAssembler assembler = new AppUserResponseAssembler();

    @Test
    public void shouldMapToPageWhenValidData() {
        Pageable pageable = PageRequest.of(7, 2);
        Long userId1 = 20L, userId2 = 10L;
        String username1 = "username20", username2 = "username1";
        Long expectedTotalElements = 70L;
        AppUserEntity appUser1 = createAppUserEntity(userId1, username1);
        AppUserEntity appUser2 = createAppUserEntity(userId2, username2);
        Page<AppUserEntity> pageUsers = createPageUsers(pageable, expectedTotalElements, appUser1, appUser2);
        UserRole user1Role1 = UserRole.USER, user1Role2 = UserRole.CENTER_ADMIN, user1Role3 = UserRole.CENTER_CREATOR;
        UserRole user2Role1 = UserRole.USER, user2Role2 = UserRole.CENTER_ADMIN;
        Set<UserRole> expectedUser1Roles = Set.of(user1Role1, user1Role2, user1Role3);
        Set<UserRole> expectedUser2Roles = Set.of(user2Role1, user2Role2);
        AppUserResponse expectedResponse1 = new AppUserResponse(userId1, username1, expectedUser1Roles);
        AppUserResponse expectedResponse2 = new AppUserResponse(userId2, username2, expectedUser2Roles);
        List<AppUsersRoleEntity> usersRoles = List.of(
                createAppUsersRoleEntity(1L, userId2, user2Role1),
                createAppUsersRoleEntity(2L, userId1, user1Role1),
                createAppUsersRoleEntity(3L, userId2, user2Role2),
                createAppUsersRoleEntity(4L, userId1, user1Role3),
                createAppUsersRoleEntity(5L, userId1, user1Role2));

        Page<AppUserResponse> userResponses = assertDoesNotThrow(() -> assembler.toPage(pageUsers, usersRoles));
        assertEquals(List.of(expectedResponse1, expectedResponse2), userResponses.getContent());
        assertEquals(pageable, userResponses.getPageable());
        assertEquals(expectedTotalElements, userResponses.getTotalElements());
    }

    @Test
    public void shouldReturnEmptyPageWhenEmptyData() {
        Long expectedTotalElements = 0L;
        Pageable pageable = PageRequest.of(0, 10);
        Page<AppUserEntity> pageUsers = createPageUsers(pageable, expectedTotalElements);
        List<AppUsersRoleEntity> usersRoles = List.of();

        Page<AppUserResponse> userResponses = assertDoesNotThrow(() -> assembler.toPage(pageUsers, usersRoles));
        assertEquals(List.of(), userResponses.getContent());
        assertEquals(pageable, userResponses.getPageable());
        assertEquals(expectedTotalElements, userResponses.getTotalElements());
    }

    private AppUserEntity createAppUserEntity(Long id, String username) {
        AppUserEntity appUserEntity = new AppUserEntity(id, username, "password-hash", new HashSet<>());
        ReflectionTestUtils.setField(appUserEntity, "roles",
                Hibernate.<UserRole>set().createDetachedInstance());
        return appUserEntity;
    }

    private AppUsersRoleEntity createAppUsersRoleEntity(Long id, Long userId, UserRole role) {
        AppUsersRoleEntity appUsersRoleEntity = new AppUsersRoleEntity();
        ReflectionTestUtils.setField(appUsersRoleEntity, "id", id);
        ReflectionTestUtils.setField(appUsersRoleEntity, "userId", userId);
        ReflectionTestUtils.setField(appUsersRoleEntity, "role", role);
        return appUsersRoleEntity;
    }

    private Page<AppUserEntity> createPageUsers(Pageable pageable, Long totalElem, AppUserEntity... appUserEntities) {
        return new PageImpl<>(Arrays.stream(appUserEntities).toList(), pageable, totalElem);
    }
}
