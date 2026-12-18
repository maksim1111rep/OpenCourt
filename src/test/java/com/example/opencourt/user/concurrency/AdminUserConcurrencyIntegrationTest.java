package com.example.opencourt.user.concurrency;

import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.controller.response.AdminUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.service.AdminUserService;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AdminUserConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private UserRoleService userRoleService;

    @MockitoSpyBean
    private AppUserRepository appUserRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageService storageService;

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE app_users CASCADE");
    }

    @Test
    public void shouldPreserveUserSnapshotWhenRolesChangeDuringReading() throws Exception {
        Long userId = appUserRepository.save(new AppUserEntity("user1", "encoded-password")).getId();
        AdminUserResponse original = new AdminUserResponse(userId, "user1", Set.of(UserRole.USER), 0L);
        Set<UserRole> updatedRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        Long expectedUpdatedVersion = 1L;
        AdminUserResponse updated = new AdminUserResponse(userId, "user1", updatedRoles, expectedUpdatedVersion);

        CountDownLatch userLoaded = new CountDownLatch(1), releaseReading = new CountDownLatch(1);
        Answer<?> repositoryAnswer =
                Mockito.mockingDetails(appUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            Optional<?> result = (Optional<?>) repositoryAnswer.answer(invocation);
            assertFalse(entityManagerFactory.getPersistenceUnitUtil().isLoaded(result.orElseThrow(), "roles"));
            userLoaded.countDown();
            assertTrue(releaseReading.await(10, TimeUnit.SECONDS), "User reading was not released");
            return result;
        }).doAnswer(repositoryAnswer).when(appUserRepository).findById(userId);

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<AdminUserResponse> reading = executor.submit(() -> adminUserService.get(userId));
            try {
                assertTrue(userLoaded.await(5, TimeUnit.SECONDS), "User was not loaded");
                assertDoesNotThrow(() -> userRoleService.addRole(userId, UserRole.CENTER_ADMIN));

                Long version = jdbcTemplate.queryForObject(
                        "SELECT version FROM app_users WHERE id = ?", Long.class, userId);
                Set<String> roles = Set.copyOf(jdbcTemplate.queryForList(
                        "SELECT role FROM app_users_role WHERE user_id = ?", String.class, userId));
                assertEquals(expectedUpdatedVersion, version);
                assertEquals(Set.of("USER", "CENTER_ADMIN"), roles);
            } finally {
                releaseReading.countDown();
            }
            AdminUserResponse actual = assertDoesNotThrow(() -> reading.get(5, TimeUnit.SECONDS));
            assertEquals(original, actual);
        }

        AdminUserResponse latest = assertDoesNotThrow(() -> adminUserService.get(userId));
        assertEquals(updated, latest);
    }
}
