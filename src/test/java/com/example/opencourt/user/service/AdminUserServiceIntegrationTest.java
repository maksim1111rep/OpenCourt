package com.example.opencourt.user.service;

import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.controller.response.AdminUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AdminUserServiceIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE app_users CASCADE");
    }

    @Test
    public void shouldReturnUserWithRolesAndVersionWhenUserExists() {
        AppUserEntity user = new AppUserEntity("user1", "encoded-password");
        user.addRole(UserRole.CENTER_ADMIN);
        Long userId = appUserRepository.save(user).getId();
        userRoleService.addRole(userId, UserRole.CENTER_CREATOR);
        Long version = jdbcTemplate.queryForObject("SELECT version FROM app_users WHERE id = ?", Long.class, userId);
        Set<UserRole> expectedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR);
        AdminUserResponse expected = new AdminUserResponse(userId, "user1", expectedRoles, version);

        AdminUserResponse actual = assertDoesNotThrow(() -> adminUserService.get(userId));

        assertEquals(expected, actual);
    }
}
