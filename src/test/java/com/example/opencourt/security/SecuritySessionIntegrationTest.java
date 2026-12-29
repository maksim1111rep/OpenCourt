package com.example.opencourt.security;

import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.LogoutRequest;
import com.example.opencourt.auth.controller.request.RefreshTokenRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.service.AuthService;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.controller.request.AddUserRoleRequest;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockPart;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
public class SecuritySessionIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AuthService authService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private StorageService storageService;

    private record AuthenticatedUser(Long id, String authorization) {
    }

    @AfterEach
    public void clearTables() {
        jdbcTemplate.execute("TRUNCATE TABLE auth_refresh_tokens, auth_sessions, app_users_role, app_users, "
                + "sports_center CASCADE");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldReturnAdminSportsCenterWhenSenderHasHeadAdminRoleOverHttp(boolean approved) throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        UUID sportsCenterId = createSportsCenter(owner.authorization());
        jdbcTemplate.update("UPDATE sports_center SET approved = ? WHERE id = ?", approved, sportsCenterId);
        String expectedName = "Center", expectedCityName = "Москва", expectedAddress = "Lenina 1";

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/{id}", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isOk(), content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON),
                        jsonPath("$.id").value(sportsCenterId.toString()), jsonPath("$.approved").value(approved),
                        jsonPath("$.ownerId").value(owner.id()), jsonPath("$.name").value(expectedName),
                        jsonPath("$.city.name").value(expectedCityName), jsonPath("$.address").value(expectedAddress));
    }

    @ParameterizedTest
    @MethodSource("nonHeadAdminAdditionalRoles")
    public void shouldRejectAdminSportsCenterWhenSenderHasNoHeadAdminRoleOverHttp(Set<UserRole> roles)
            throws Exception {
        AuthenticatedUser caller = registerUser("user1", roles.toArray((UserRole[]::new)));
        AuthenticatedUser owner = roles.contains(UserRole.CENTER_CREATOR) ? caller :
                registerUser("owner", UserRole.CENTER_CREATOR);
        UUID sportsCenterId = createSportsCenter(owner.authorization());

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/{id}", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, caller.authorization())))
                .andExpect(status().isForbidden());
    }

    @Test
    public void shouldRejectAdminSportsCenterWhenAccessTokenIsMissingOverHttp() throws Exception {
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        UUID sportsCenterId = createSportsCenter(owner.authorization());

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/{id}", sportsCenterId)))
                .andExpect(status().isUnauthorized());
    }

    private static Stream<Set<UserRole>> nonHeadAdminAdditionalRoles() {
        return Stream.of(Set.of(), Set.of(UserRole.CENTER_CREATOR), Set.of(UserRole.CENTER_ADMIN),
                Set.of(UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
    }

    @Test
    public void shouldRejectGettingAdminsWhenCreatorDoesNotOwnCenterOverHttp() throws Exception {
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        AuthenticatedUser assignedAdmin = registerUser("user1");
        UUID sportsCenterId = createSportsCenter(owner.authorization());
        int expectedAdminCount = 1;
        Long expectedAdminId = assignedAdmin.id();

        assertDoesNotThrow(() -> mockMvc.perform(assignmentRequest(sportsCenterId, assignedAdmin.id(),
                        currentSportsCenterVersion(sportsCenterId))
                        .header(HttpHeaders.AUTHORIZATION, owner.authorization())))
                .andExpect(status().isNoContent());

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, owner.authorization())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admins.content.length()").value(expectedAdminCount))
                .andExpect(jsonPath("$.admins.content[0].id").value(expectedAdminId));

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, creator.authorization())))
                .andExpect(status().isForbidden());
    }

    @Test
    public void shouldRejectRemovalWhenCreatorDoesNotOwnCenterOverHttp() throws Exception {
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        AuthenticatedUser admin = registerUser("admin", UserRole.CENTER_ADMIN);
        UUID centerId = createSportsCenter(owner.authorization());
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                centerId, admin.id());
        Long expectedVersion = currentSportsCenterVersion(centerId);
        List<Long> expectedAdmins = List.of(admin.id());

        assertDoesNotThrow(() -> mockMvc.perform(removalRequest(centerId, admin.id(), expectedVersion)
                        .header(HttpHeaders.AUTHORIZATION, creator.authorization())))
                .andExpect(status().isForbidden());

        assertEquals(expectedAdmins, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, centerId));
        assertEquals(expectedVersion, currentSportsCenterVersion(centerId));
    }

    @Test
    public void shouldRejectAdminPatchWithSameTokenAfterAssignmentIsRemovedOverHttp() throws Exception {
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        AuthenticatedUser admin = registerUser("admin");
        UUID centerId = createSportsCenter(owner.authorization());
        String expectedName = "Before removal";
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");
        List<Long> expectedAdmins = List.of();

        assertDoesNotThrow(() -> mockMvc.perform(assignmentRequest(centerId, admin.id(),
                        currentSportsCenterVersion(centerId))
                        .header(HttpHeaders.AUTHORIZATION, owner.authorization())))
                .andExpect(status().isNoContent());
        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(centerId,
                        currentSportsCenterVersion(centerId), expectedName)
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.name").value(expectedName));
        assertDoesNotThrow(() -> mockMvc.perform(removalRequest(centerId, admin.id(),
                        currentSportsCenterVersion(centerId))
                        .header(HttpHeaders.AUTHORIZATION, owner.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        Long versionAfterRemoval = currentSportsCenterVersion(centerId);

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(centerId, versionAfterRemoval,
                        "After removal")
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpect(status().isForbidden());

        assertEquals(expectedRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, admin.id())));
        assertEquals(expectedAdmins, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, centerId));
        assertEquals(expectedName, jdbcTemplate.queryForObject(
                "SELECT name FROM sports_center WHERE id = ?", String.class, centerId));
        assertEquals(versionAfterRemoval, currentSportsCenterVersion(centerId));
    }

    @Test
    public void shouldPreserveDataWhenNonOwnerCreatorAttemptsAssignmentOverHttp() throws Exception {
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        AuthenticatedUser assignedUser = registerUser("user1");
        UUID sportsCenterId = createSportsCenter(owner.authorization());
        Long expectedVersion = currentSportsCenterVersion(sportsCenterId);
        Set<String> expectedRoles = Set.of("USER");
        List<Long> expectedAdminIds = List.of();

        assertDoesNotThrow(() -> mockMvc.perform(assignmentRequest(sportsCenterId, assignedUser.id(), expectedVersion)
                        .header(HttpHeaders.AUTHORIZATION, creator.authorization())))
                .andExpect(status().isForbidden());

        assertEquals(expectedRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, assignedUser.id())));
        assertEquals(expectedAdminIds, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, sportsCenterId));
        assertEquals(owner.id(), jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
        assertEquals(expectedVersion, currentSportsCenterVersion(sportsCenterId));
    }

    @Test
    public void shouldRejectAssignmentWithSameTokenAfterCreatorRoleIsRevokedOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        AuthenticatedUser assignedAdmin = registerUser("user1");
        AuthenticatedUser candidate = registerUser("user2");
        UUID sportsCenterId = createSportsCenter(creator.authorization());
        Set<String> expectedCreatorRoles = Set.of("USER"), expectedCandidateRoles = Set.of("USER");
        Set<String> expectedAdminRoles = Set.of("USER", "CENTER_ADMIN");
        List<Long> expectedAdminIds = List.of(assignedAdmin.id());

        assertDoesNotThrow(() -> mockMvc.perform(assignmentRequest(sportsCenterId, assignedAdmin.id(),
                        currentSportsCenterVersion(sportsCenterId))
                        .header(HttpHeaders.AUTHORIZATION, creator.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        creator.id(), UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        Long versionAfterRevocation = currentSportsCenterVersion(sportsCenterId);

        assertDoesNotThrow(() -> mockMvc.perform(assignmentRequest(sportsCenterId, candidate.id(),
                        versionAfterRevocation).header(HttpHeaders.AUTHORIZATION, creator.authorization())))
                .andExpect(status().isForbidden());

        assertEquals(expectedCreatorRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, creator.id())));
        assertEquals(expectedCandidateRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, candidate.id())));
        assertEquals(expectedAdminRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, assignedAdmin.id())));
        assertEquals(expectedAdminIds, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, sportsCenterId));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
        assertEquals(versionAfterRevocation, currentSportsCenterVersion(sportsCenterId));
    }

    @Test
    public void shouldPublishCenterWhenHeadAdminApprovesItOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        UUID sportsCenterId = createSportsCenter(creator.authorization());
        Long initialVersion = currentSportsCenterVersion(sportsCenterId), expectedVersion = initialVersion + 1;
        String entityTag = String.format("\"%d\"", initialVersion), expectedName = "Center";
        int expectedPendingCount = 1;

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}", sportsCenterId)))
                .andExpect(status().isNotFound());
        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.content.length()").value(expectedPendingCount),
                        jsonPath("$.content[0].id").value(sportsCenterId.toString()));

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())
                        .header(HttpHeaders.IF_MATCH, entityTag)))
                .andExpectAll(status().isNoContent(), content().string(""));

        assertTrue(jdbcTemplate.queryForObject(
                "SELECT approved FROM sports_center WHERE id = ?", Boolean.class, sportsCenterId));
        assertEquals(expectedVersion, currentSportsCenterVersion(sportsCenterId));
        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}", sportsCenterId)))
                .andExpectAll(status().isOk(), jsonPath("$.id").value(sportsCenterId.toString()),
                        jsonPath("$.version").value(expectedVersion), jsonPath("$.name").value(expectedName));
        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.content").isEmpty());
    }

    @Test
    public void shouldPreservePendingCenterWhenCreatorAttemptsApprovalOverHttp() throws Exception {
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        UUID sportsCenterId = createSportsCenter(creator.authorization());
        Long expectedVersion = currentSportsCenterVersion(sportsCenterId);
        String entityTag = String.format("\"%d\"", expectedVersion);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, creator.authorization())
                        .header(HttpHeaders.IF_MATCH, entityTag)))
                .andExpect(status().isForbidden());

        assertFalse(jdbcTemplate.queryForObject(
                "SELECT approved FROM sports_center WHERE id = ?", Boolean.class, sportsCenterId));
        assertEquals(expectedVersion, currentSportsCenterVersion(sportsCenterId));
    }

    @Test
    public void shouldReturnUpdatedRolesAndVersionWhenHeadAdminGrantsRoleOverHttp() throws Exception {
        AuthenticatedUser admin = registerUser("admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser user = registerUser("user1");
        AddUserRoleRequest request = new AddUserRoleRequest(UserRole.CENTER_ADMIN);
        long originalVersion = 0L, updatedVersion = 1L;

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/users/{userId}", user.id())
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.id").value(user.id()),
                        jsonPath("$.roles").value(containsInAnyOrder("USER")),
                        jsonPath("$.version").value(originalVersion));

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", user.id())
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request))
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpect(status().isNoContent());

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/users/{userId}", user.id())
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.id").value(user.id()),
                        jsonPath("$.roles").value(containsInAnyOrder("USER", "CENTER_ADMIN")),
                        jsonPath("$.version").value(updatedVersion));
    }

    @Test
    public void shouldAllowCreatingSportsCenterWithSameTokenWhenAdminGrantsCreatorRoleOverHttp() throws Exception {
        LoginResponse userTokens = postForTokens("/auth/register", new RegisterRequest("user1", "password123"), 201);
        LoginResponse adminTokens = postForTokens("/auth/register", new RegisterRequest("admin", "password123"), 201);
        Long userId = appUserRepository.findByUsername("user1").orElseThrow().getId();
        Long adminId = appUserRepository.findByUsername("admin").orElseThrow().getId();
        jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, 'HEAD_ADMIN')", adminId);
        String authorization = "Bearer " + userTokens.accessToken();
        AddUserRoleRequest request = new AddUserRoleRequest(UserRole.CENTER_CREATOR);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, authorization)))
                .andExpect(status().isForbidden());
        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", userId)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())))
                .andExpect(status().isNoContent());
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, authorization)))
                .andExpect(status().isCreated());
    }

    @Test
    public void shouldRejectCreatingSportsCenterWithSameAccessTokenAfterLogout() throws Exception {
        String username = "creator";
        RegisterRequest registerRequest = new RegisterRequest(username, "password123");
        LoginResponse tokens = assertDoesNotThrow(() -> authService.register(registerRequest));
        Long userId = appUserRepository.findByUsername(username).orElseThrow().getId();
        jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, 'CENTER_CREATOR')", userId);
        String authorization = "Bearer " + tokens.accessToken();
        LogoutRequest logoutRequest = new LogoutRequest(tokens.refreshToken());

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, authorization)))
                .andExpect(status().isCreated());
        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(logoutRequest))))
                .andExpect(status().isNoContent());
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, authorization)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void shouldCompleteAuthenticationLifecycleOverHttpAndRejectTokensAfterLogout() throws Exception {
        String username = "creator", password = "password123";
        LoginResponse registrationTokens = postForTokens(
                "/auth/register", new RegisterRequest(username, password), 201);
        Long userId = appUserRepository.findByUsername(username).orElseThrow().getId();
        jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, 'CENTER_CREATOR')", userId);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + registrationTokens.accessToken())))
                .andExpect(status().isCreated());
        LoginResponse loginTokens = postForTokens("/auth/login", new LoginRequest(username, password), 200);
        LoginResponse refreshedTokens = postForTokens(
                "/auth/refresh", new RefreshTokenRequest(loginTokens.refreshToken()), 200);
        assertNotEquals(loginTokens.refreshToken(), refreshedTokens.refreshToken());

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshedTokens.accessToken())))
                .andExpect(status().isCreated());
        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LogoutRequest(refreshedTokens.refreshToken())))))
                .andExpect(status().isNoContent());
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshedTokens.accessToken())))
                .andExpect(status().isUnauthorized());
        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new RefreshTokenRequest(refreshedTokens.refreshToken())))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void shouldKeepOtherSessionUsableOverHttpWhenLogoutSucceeds() throws Exception {
        String username = "creator", password = "password123";
        LoginResponse otherSessionTokens = postForTokens(
                "/auth/register", new RegisterRequest(username, password), 201);
        Long userId = appUserRepository.findByUsername(username).orElseThrow().getId();
        jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, 'CENTER_CREATOR')", userId);
        LoginResponse logoutSessionTokens = postForTokens("/auth/login", new LoginRequest(username, password), 200);
        LogoutRequest logoutRequest = new LogoutRequest(logoutSessionTokens.refreshToken());

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(logoutRequest))))
                .andExpect(status().isNoContent());
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherSessionTokens.accessToken())))
                .andExpect(status().isCreated());
        LoginResponse refreshedTokens = postForTokens(
                "/auth/refresh", new RefreshTokenRequest(otherSessionTokens.refreshToken()), 200);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshedTokens.accessToken())))
                .andExpect(status().isCreated());
    }

    @Test
    public void shouldReturnSameErrorWithoutCreatingTokensWhenLoginCredentialsAreInvalid() throws Exception {
        String username = "user1", password = "password123";
        appUserRepository.save(new AppUserEntity(username, passwordEncoder.encode(password)));
        LoginRequest unknownUserRequest = new LoginRequest("unknown", password);
        LoginRequest wrongPasswordRequest = new LoginRequest(username, "wrong-password");
        int expectedSessionCount = 0, expectedRefreshTokenCount = 0;

        MvcResult unknownUserResult = assertDoesNotThrow(() -> mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(unknownUserRequest))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Bad credentials"))
                .andReturn();
        assertEquals(expectedSessionCount,
                jdbcTemplate.queryForObject("SELECT count(*) FROM auth_sessions", Integer.class));
        assertEquals(expectedRefreshTokenCount,
                jdbcTemplate.queryForObject("SELECT count(*) FROM auth_refresh_tokens", Integer.class));
        MvcResult wrongPasswordResult = assertDoesNotThrow(() -> mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(wrongPasswordRequest))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Bad credentials"))
                .andReturn();

        JsonNode unknownUserError = objectMapper.readTree(unknownUserResult.getResponse().getContentAsString());
        JsonNode wrongPasswordError = objectMapper.readTree(wrongPasswordResult.getResponse().getContentAsString());
        assertNotNull(unknownUserError.get("detail"));
        assertEquals(unknownUserError.get("detail"), wrongPasswordError.get("detail"));
        assertEquals(expectedSessionCount,
                jdbcTemplate.queryForObject("SELECT count(*) FROM auth_sessions", Integer.class));
        assertEquals(expectedRefreshTokenCount,
                jdbcTemplate.queryForObject("SELECT count(*) FROM auth_refresh_tokens", Integer.class));
    }

    @Test
    public void shouldRejectCreationWithSameTokenAfterCreatorRoleIsRevokedOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);
        int expectedCenterCount = 1;
        createSportsCenter(creator.authorization());

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        creator.id(), UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, creator.authorization())))
                .andExpect(status().isForbidden());

        assertEquals(expectedCenterCount,
                jdbcTemplate.queryForObject("SELECT count(*) FROM sports_center", Integer.class));
    }

    @Test
    public void shouldReturnNoContentWhenRoleIsRevokedTwiceOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser creator = registerUser("creator", UserRole.CENTER_CREATOR);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        creator.id(), UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        creator.id(), UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
    }

    @Test
    public void shouldRejectAssignedAdminPatchWithSameTokenAfterAdminRoleIsRevokedOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser owner = registerUser("owner", UserRole.CENTER_CREATOR);
        AuthenticatedUser admin = registerUser("center-admin", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        UUID sportsCenterId = createSportsCenter(owner.authorization());
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                sportsCenterId, admin.id());
        String expectedName = "Before revocation";
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR");
        List<Long> expectedAdminIds = List.of();

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(sportsCenterId,
                        currentSportsCenterVersion(sportsCenterId), expectedName)
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.name").value(expectedName));
        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        admin.id(), UserRole.CENTER_ADMIN)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        Long versionAfterRevocation = currentSportsCenterVersion(sportsCenterId);

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(sportsCenterId,
                        versionAfterRevocation, "After revocation")
                        .header(HttpHeaders.AUTHORIZATION, admin.authorization())))
                .andExpect(status().isForbidden());

        assertEquals(expectedName, jdbcTemplate.queryForObject(
                "SELECT name FROM sports_center WHERE id = ?", String.class, sportsCenterId));
        assertEquals(versionAfterRevocation, currentSportsCenterVersion(sportsCenterId));
        assertEquals(owner.id(), jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
        assertEquals(expectedRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, admin.id())));
        assertEquals(expectedAdminIds, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, sportsCenterId));
    }

    @Test
    public void shouldPreserveAssignedAdminAccessAfterCreatorRoleIsRevokedOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser caller = registerUser("creator-admin", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        UUID sportsCenterId = createSportsCenter(caller.authorization());
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                sportsCenterId, caller.id());
        String expectedName = "After revocation";
        Set<String> expectedRoles = Set.of("USER", "CENTER_ADMIN");
        List<Long> expectedAdminIds = List.of(caller.id());

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(sportsCenterId,
                        currentSportsCenterVersion(sportsCenterId), "Before revocation")
                        .header(HttpHeaders.AUTHORIZATION, caller.authorization())))
                .andExpect(status().isOk());
        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        caller.id(), UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        Long versionAfterRevocation = currentSportsCenterVersion(sportsCenterId);

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(sportsCenterId,
                        versionAfterRevocation, expectedName)
                        .header(HttpHeaders.AUTHORIZATION, caller.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.name").value(expectedName));

        assertEquals(expectedName, jdbcTemplate.queryForObject(
                "SELECT name FROM sports_center WHERE id = ?", String.class, sportsCenterId));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
        assertEquals(expectedRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, caller.id())));
        assertEquals(expectedAdminIds, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, sportsCenterId));
    }

    @Test
    public void shouldPreserveOwnerAccessAfterAdminRoleIsRevokedOverHttp() throws Exception {
        AuthenticatedUser headAdmin = registerUser("head-admin", UserRole.HEAD_ADMIN);
        AuthenticatedUser caller = registerUser("creator-admin", UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        UUID sportsCenterId = createSportsCenter(caller.authorization());
        jdbcTemplate.update("INSERT INTO sports_center_admin (sports_center_id, user_id) VALUES (?, ?)",
                sportsCenterId, caller.id());
        String expectedName = "After revocation";
        Set<String> expectedRoles = Set.of("USER", "CENTER_CREATOR");
        List<Long> expectedAdminIds = List.of();

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(sportsCenterId,
                        currentSportsCenterVersion(sportsCenterId), "Before revocation")
                        .header(HttpHeaders.AUTHORIZATION, caller.authorization())))
                .andExpect(status().isOk());
        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        caller.id(), UserRole.CENTER_ADMIN)
                        .header(HttpHeaders.AUTHORIZATION, headAdmin.authorization())))
                .andExpectAll(status().isNoContent(), content().string(""));
        Long versionAfterRevocation = currentSportsCenterVersion(sportsCenterId);

        assertDoesNotThrow(() -> mockMvc.perform(patchSportsCenterRequest(sportsCenterId,
                        versionAfterRevocation, expectedName)
                        .header(HttpHeaders.AUTHORIZATION, caller.authorization())))
                .andExpectAll(status().isOk(), jsonPath("$.name").value(expectedName));

        assertEquals(expectedName, jdbcTemplate.queryForObject(
                "SELECT name FROM sports_center WHERE id = ?", String.class, sportsCenterId));
        assertEquals(caller.id(), jdbcTemplate.queryForObject(
                "SELECT owner_id FROM sports_center WHERE id = ?", Long.class, sportsCenterId));
        assertEquals(expectedRoles, Set.copyOf(jdbcTemplate.queryForList(
                "SELECT role FROM app_users_role WHERE user_id = ?", String.class, caller.id())));
        assertEquals(expectedAdminIds, jdbcTemplate.queryForList(
                "SELECT user_id FROM sports_center_admin WHERE sports_center_id = ?", Long.class, sportsCenterId));
    }

    private LoginResponse postForTokens(String path, Object request, int expectedStatus) throws Exception {
        MvcResult result = assertDoesNotThrow(() -> mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request))))
                .andExpect(status().is(expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();
        return assertDoesNotThrow(() -> objectMapper.readValue(result.getResponse().getContentAsString(),
                LoginResponse.class));
    }

    private AuthenticatedUser registerUser(String username, UserRole... roles) throws Exception {
        LoginResponse tokens = postForTokens("/auth/register", new RegisterRequest(username, "password123"), 201);
        Long userId = appUserRepository.findByUsername(username).orElseThrow().getId();
        for (UserRole role : roles) {
            jdbcTemplate.update("INSERT INTO app_users_role (user_id, role) VALUES (?, ?)", userId, role.name());
        }
        return new AuthenticatedUser(userId, "Bearer " + tokens.accessToken());
    }

    private UUID createSportsCenter(String authorization) throws Exception {
        MvcResult result = assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers")
                        .part(createMetadataPart()).header(HttpHeaders.AUTHORIZATION, authorization)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(response.get("id").asString());
    }

    private Long currentSportsCenterVersion(UUID sportsCenterId) {
        return jdbcTemplate.queryForObject("SELECT version FROM sports_center WHERE id = ?",
                Long.class, sportsCenterId);
    }

    private MockHttpServletRequestBuilder removalRequest(UUID centerId, Long targetId, Long version) {
        return delete("/sports-centers/{id}/admins/{userId}", centerId, targetId)
                .header(HttpHeaders.IF_MATCH, String.format("\"%d\"", version));
    }

    private MockHttpServletRequestBuilder assignmentRequest(UUID sportsCenterId, Long assignedUserId, Long version) {
        return post("/sports-centers/{centerId}/assign-admin", sportsCenterId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("userId", assignedUserId)))
                .header(HttpHeaders.IF_MATCH, String.format("\"%d\"", version));
    }

    private MockMultipartHttpServletRequestBuilder patchSportsCenterRequest(UUID sportsCenterId, Long version,
                                                                           String name) {
        MockPart metadata = new MockPart("metadata", objectMapper.writeValueAsBytes(Map.of("name", name)));
        metadata.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return multipart(HttpMethod.PATCH, "/sports-centers/{id}", sportsCenterId)
                .part(metadata)
                .header(HttpHeaders.IF_MATCH, String.format("\"%d\"", version));
    }

    private MockPart createMetadataPart() {
        List<CreateDayScheduleRequest> weekSchedule = Arrays.stream(DayOfWeek.values())
                .map(day -> new CreateDayScheduleRequest(day, DayType.DAY_OFF, List.of()))
                .toList();
        CreateSportsCenterRequest request = new CreateSportsCenterRequest(
                "Center", moscowId(), "Lenina 1", weekSchedule, "+79001234567", List.of());
        MockPart metadataPart = new MockPart("metadata", objectMapper.writeValueAsBytes(request));
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return metadataPart;
    }
}
