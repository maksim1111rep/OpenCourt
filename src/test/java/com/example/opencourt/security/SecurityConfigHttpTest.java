package com.example.opencourt.security;

import com.example.opencourt.auth.controller.AuthController;
import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.persistence.AuthSessionEntity;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.auth.service.AuthService;
import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.example.opencourt.auth.service.JwtIdExtractor;
import com.example.opencourt.auth.service.JwtService;
import com.example.opencourt.sportscenters.controller.PatchFieldValidatorConfig;
import com.example.opencourt.sportscenters.controller.PatchFieldValueExtractor;
import com.example.opencourt.sportscenters.controller.AdminSportsCenterController;
import com.example.opencourt.sportscenters.controller.SportsCenterController;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.user.repository.AppUserRepository;
import com.example.opencourt.user.controller.AdminUserController;
import com.example.opencourt.user.controller.request.AddUserRoleRequest;
import com.example.opencourt.user.service.AdminUserService;
import com.example.opencourt.user.service.UserRoleService;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.controller.response.AdminUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockPart;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, SportsCenterController.class, AdminUserController.class,
        AdminSportsCenterController.class})
@Import({SecurityConfig.class, DatabaseJwtAuthoritiesConverter.class, JwtIdExtractor.class, JwtService.class,
        PatchFieldValidatorConfig.class, PatchFieldValueExtractor.class})
@ActiveProfiles("test")
public class SecurityConfigHttpTest {

    private static final Long SESSION_ID = 10L;
    private static final String ENTITY_TAG = "\"5\"";
    private static final Long EXPECTED_VERSION = 5L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Value("${app.jwt.issuer}")
    private String issuer;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private SportsCenterService sportsCenterService;

    @MockitoBean
    private AdminUserService adminUserService;

    @MockitoBean
    private UserRoleService userRoleService;

    @MockitoBean
    private AdminSportsCenterService adminSportsCenterService;

    @MockitoBean
    private VersionEntityTagCodec versionEntityTagCodec;

    @MockitoBean
    private AppUserRepository appUserRepository;

    @MockitoBean
    private AuthSessionRepository authSessionRepository;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @ParameterizedTest
    @MethodSource("assignmentRoleSets")
    public void shouldAllowGettingAdminsWhenSenderHasRequiredRole(Set<UserRole> roles) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L, version = 3L;
        int pageNumber = 0, pageSize = 20;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        SportsCenterAdminsResponse response =
                new SportsCenterAdminsResponse(version, Page.empty(PageRequest.of(pageNumber, pageSize)));
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(sportsCenterService.getAdmins(centerId, pageNumber, pageSize, senderId)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", centerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isOk());

        verify(sportsCenterService).getAdmins(centerId, pageNumber, pageSize, senderId);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CENTER_ADMIN"})
    public void shouldRejectGettingAdminsWhenSenderHasNoRequiredRole(UserRole role) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password",
                EnumSet.of(UserRole.USER, role));
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", centerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sportsCenterService, versionEntityTagCodec);
    }

    @Test
    public void shouldRejectGettingAdminsWhenAccessTokenIsMissing() throws Exception {
        UUID centerId = UUID.randomUUID();

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", centerId)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(appUserRepository, authSessionRepository, sportsCenterService, versionEntityTagCodec);
    }

    @ParameterizedTest
    @MethodSource("assignmentRoleSets")
    public void shouldAllowAssigningAdminWhenSenderHasRequiredRole(Set<UserRole> roles) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L, assignedUserId = 10L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpectAll(status().isNoContent(), content().string(""));

        verify(versionEntityTagCodec).parseVersion(ENTITY_TAG);
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, EXPECTED_VERSION, senderId);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CENTER_ADMIN"})
    public void shouldRejectAssigningAdminWhenSenderHasNoRequiredRole(UserRole role) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password",
                EnumSet.of(UserRole.USER, role));
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(versionEntityTagCodec, sportsCenterService);
    }

    @Test
    public void shouldRejectAssigningAdminWhenAccessTokenIsMissing() throws Exception {
        UUID centerId = UUID.randomUUID();

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(versionEntityTagCodec, sportsCenterService);
    }

    @Test
    public void shouldReturnForbiddenWhenAssignmentServiceDeniesAccess() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L, assignedUserId = 10L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        doThrow(new AccessDeniedException("User does not have permission to assign a sports center administrator"))
                .when(sportsCenterService).assignAdmin(centerId, assignedUserId, EXPECTED_VERSION, senderId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isForbidden());

        verify(versionEntityTagCodec).parseVersion(ENTITY_TAG);
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, EXPECTED_VERSION, senderId);
    }

    @ParameterizedTest
    @MethodSource("removalRoleSets")
    public void shouldAllowRemovingAdminWhenSenderHasRequiredRole(Set<UserRole> roles) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L, targetId = 10L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpectAll(status().isNoContent(), content().string(""));

        verify(versionEntityTagCodec).parseVersion(ENTITY_TAG);
        verify(sportsCenterService).removeAdmin(centerId, targetId, EXPECTED_VERSION, senderId);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CENTER_ADMIN"})
    public void shouldRejectRemovingAdminWhenSenderHasNoRequiredRole(UserRole role) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L, targetId = 10L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password",
                EnumSet.of(UserRole.USER, role));
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(versionEntityTagCodec, sportsCenterService);
    }

    @Test
    public void shouldRejectRemovingAdminWhenAccessTokenIsMissing() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long targetId = 10L;

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetId)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(versionEntityTagCodec, sportsCenterService);
    }

    private static Stream<Set<UserRole>> removalRoleSets() {
        return Stream.of(
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN),
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_ADMIN),
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
    }

    private static Stream<Set<UserRole>> assignmentRoleSets() {
        return Stream.of(
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN),
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_ADMIN),
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
    }

    @ParameterizedTest
    @MethodSource("headAdminRoleSets")
    public void shouldAllowApprovingCenterWhenSenderHasHeadAdminRole(Set<UserRole> roles) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isNoContent());

        verify(versionEntityTagCodec).parseVersion(ENTITY_TAG);
        verify(adminSportsCenterService).approve(centerId, EXPECTED_VERSION, senderId);
    }

    @ParameterizedTest
    @MethodSource("nonHeadAdminRoleSets")
    public void shouldRejectApprovingCenterWhenSenderHasNoHeadAdminRole(Set<UserRole> roles) throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(versionEntityTagCodec, adminSportsCenterService);
    }

    @Test
    public void shouldRejectApprovingCenterWhenAccessTokenIsMissing() throws Exception {
        UUID centerId = UUID.randomUUID();

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(versionEntityTagCodec, adminSportsCenterService);
    }

    @Test
    public void shouldReturnForbiddenWhenApprovalServiceDeniesAccess() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long senderId = 5L;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        doThrow(new AccessDeniedException("User does not have permission to approve a sports center"))
                .when(adminSportsCenterService).approve(centerId, EXPECTED_VERSION, senderId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.IF_MATCH, ENTITY_TAG)))
                .andExpect(status().isForbidden());

        verify(versionEntityTagCodec).parseVersion(ENTITY_TAG);
        verify(adminSportsCenterService).approve(centerId, EXPECTED_VERSION, senderId);
    }

    @ParameterizedTest
    @MethodSource("headAdminRoleSets")
    public void shouldAllowGettingPendingCentersWhenSenderHasHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 5L;
        int pageNumber = 0, pageSize = 20;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        Page<PendingSportsCenterResponse> pendingPage = Page.empty(PageRequest.of(pageNumber, pageSize));
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(adminSportsCenterService.getPendingCenters(pageNumber, pageSize)).thenReturn(pendingPage);

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isOk());

        verify(adminSportsCenterService).getPendingCenters(pageNumber, pageSize);
    }

    @ParameterizedTest
    @MethodSource("nonHeadAdminRoleSets")
    public void shouldRejectGettingPendingCentersWhenSenderHasNoHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 5L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(adminSportsCenterService);
    }

    @Test
    public void shouldRejectGettingPendingCentersWhenAccessTokenIsMissing() throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(adminSportsCenterService);
    }

    @ParameterizedTest
    @MethodSource("headAdminRoleSets")
    public void shouldAllowGettingUserWhenSenderHasHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 1L, userId = 2L;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        AdminUserResponse response = new AdminUserResponse(userId, "user2", Set.of(UserRole.USER), 0L);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(adminUserService.get(userId)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/users/{userId}", userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isOk());

        verify(adminUserService).get(userId);
    }

    @ParameterizedTest
    @MethodSource("nonHeadAdminRoleSets")
    public void shouldRejectGettingUserWhenSenderHasNoHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 1L, userId = 2L;
        AppUserEntity sender = new AppUserEntity(senderId, "user1", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/users/{userId}", userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(adminUserService);
    }

    @Test
    public void shouldRejectGettingUserWhenAccessTokenIsMissing() throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/users/{userId}", 2L)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(adminUserService);
    }

    @ParameterizedTest
    @MethodSource("headAdminRoleSets")
    public void shouldAllowAddingRoleWhenSenderHasHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 5L, recipientId = 6L;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        AddUserRoleRequest request = new AddUserRoleRequest(UserRole.CENTER_CREATOR);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", recipientId)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isNoContent());

        verify(userRoleService).addRole(recipientId, UserRole.CENTER_CREATOR);
    }

    @ParameterizedTest
    @MethodSource("nonHeadAdminRoleSets")
    public void shouldRejectAddingRoleWhenSenderHasNoHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 5L, recipientId = 6L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", recipientId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CENTER_CREATOR\"}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userRoleService);
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    public void shouldRejectAddingAnyRoleWhenAccessTokenIsMissing(UserRole role) throws Exception {
        Long recipientId = 6L;
        AddUserRoleRequest request = new AddUserRoleRequest(role);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", recipientId)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request))))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userRoleService);
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    public void shouldRejectAddingRoleRegardlessOfSenderRoleWhenAccessTokenIsExpired(UserRole role) throws Exception {
        Long senderId = 5L, recipientId = 6L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password",
                EnumSet.of(UserRole.USER, role));
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(authSessionRepository.findByIdForShare(SESSION_ID))
                .thenReturn(Optional.of(new AuthSessionEntity(SESSION_ID, sender, null)));
        String accessToken = signedAccessToken(senderId.toString(), SESSION_ID.toString(),
                Instant.now().minusSeconds(300));

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", recipientId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CENTER_CREATOR\"}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userRoleService);
    }

    @ParameterizedTest
    @MethodSource("revocationHeadAdminRoleSets")
    public void shouldAllowRemovingRoleWhenSenderHasHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 5L, recipientId = 6L;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        recipientId, UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpectAll(status().isNoContent(), content().string(""));

        verify(userRoleService).removeRole(recipientId, UserRole.CENTER_CREATOR);
    }

    @ParameterizedTest
    @MethodSource("nonHeadAdminRoleSets")
    public void shouldRejectRemovingRoleWhenSenderHasNoHeadAdminRole(Set<UserRole> roles) throws Exception {
        Long senderId = 5L, recipientId = 6L;
        AppUserEntity sender = new AppUserEntity(senderId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(sender);
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        recipientId, UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userRoleService);
    }

    @Test
    public void shouldRejectRemovingRoleWhenAccessTokenIsMissing() throws Exception {
        Long recipientId = 6L;

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        recipientId, UserRole.CENTER_CREATOR)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userRoleService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"expired", "revoked"})
    public void shouldRejectRemovingRoleWhenAccessTokenIsInvalid(String tokenState) throws Exception {
        Long senderId = 5L, recipientId = 6L;
        AppUserEntity sender = new AppUserEntity(senderId, "admin", "encoded-password",
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN));
        Instant now = Instant.now();
        Instant expiresAt = tokenState.equals("expired") ? now.minusSeconds(120) : now.plusSeconds(600);
        Instant revokedAt = tokenState.equals("revoked") ? now : null;
        when(appUserRepository.findByIdForShare(senderId)).thenReturn(Optional.of(sender));
        when(authSessionRepository.findByIdForShare(SESSION_ID))
                .thenReturn(Optional.of(new AuthSessionEntity(SESSION_ID, sender, revokedAt)));
        String accessToken = signedAccessToken(senderId.toString(), SESSION_ID.toString(), expiresAt);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        recipientId, UserRole.CENTER_CREATOR)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userRoleService);
    }

    private static Stream<Set<UserRole>> revocationHeadAdminRoleSets() {
        return Stream.of(Set.of(UserRole.USER, UserRole.HEAD_ADMIN),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
    }

    private static Stream<Set<UserRole>> headAdminRoleSets() {
        return Stream.of(
                Set.of(UserRole.HEAD_ADMIN),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR),
                Set.of(UserRole.USER, UserRole.HEAD_ADMIN, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
    }

    private static Stream<Set<UserRole>> nonHeadAdminRoleSets() {
        return Stream.of(
                Set.of(UserRole.USER),
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR),
                Set.of(UserRole.USER, UserRole.CENTER_ADMIN),
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN));
    }

    @Test
    public void shouldAllowRegistrationWithoutToken() throws Exception {
        RegisterRequest request = new RegisterRequest("user1", "password123");
        LoginResponse response = new LoginResponse("access-token", "refresh-token", "Bearer");
        when(authService.register(request)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request))))
                .andExpect(status().isCreated());

        verify(authService).register(request);
    }

    @Test
    public void shouldAllowLoginWithoutToken() throws Exception {
        LoginRequest request = new LoginRequest("user1", "password123");
        LoginResponse response = new LoginResponse("access-token", "refresh-token", "Bearer");
        when(authService.login(request)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request))))
                .andExpect(status().isOk());

        verify(authService).login(request);
    }

    @Test
    public void shouldAllowRefreshWithoutToken() throws Exception {
        String refreshToken = "refresh-token";
        LoginResponse response = new LoginResponse("access-token", "new-refresh-token", "Bearer");
        when(authService.refresh(refreshToken)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("refreshToken", refreshToken)))))
                .andExpect(status().isOk());

        verify(authService).refresh(refreshToken);
    }

    @Test
    public void shouldAllowLogoutWithoutToken() throws Exception {
        String refreshToken = "refresh-token";

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("refreshToken", refreshToken)))))
                .andExpect(status().isNoContent());

        verify(authService).logout(refreshToken);
    }

    @Test
    public void shouldAllowReadingSportsCenterWithoutToken() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}", sportsCenterId)))
                .andExpect(status().isNotFound());

        verify(sportsCenterService).get(sportsCenterId);
    }

    @Test
    public void shouldReturnExistingSportsCenterWithoutToken() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        String sportsCenterName = "Center";
        SportsCenter sportsCenter = mock(SportsCenter.class);
        when(sportsCenter.id()).thenReturn(sportsCenterId);
        when(sportsCenter.name()).thenReturn(sportsCenterName);
        when(sportsCenter.city()).thenReturn(moscow());
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}", sportsCenterId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sportsCenterId.toString()))
                .andExpect(jsonPath("$.name").value(sportsCenterName))
                .andExpect(jsonPath("$.city.name").value(moscow().name()));

        verify(sportsCenterService).get(sportsCenterId);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWhenBearerTokenIsNotJwt() throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWhenTokenIsExpired() throws Exception {
        mockActiveCreatorSession();
        String accessToken = signedAccessToken("5", "10", Instant.now().minusSeconds(300));

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL", "other-service"}, nullValues = "NULL")
    public void shouldRejectCreatingSportsCenterWhenTokenIssuerIsInvalid(String tokenIssuer) throws Exception {
        mockActiveCreatorSession();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject("5")
                .claim("sessionId", SESSION_ID)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        if (tokenIssuer != null) {
            claims.issuer(tokenIssuer);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWhenTokenHasNoExpiry() throws Exception {
        mockActiveCreatorSession();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("5")
                .claim("sessionId", SESSION_ID)
                .issuer(issuer)
                .issuedAt(Instant.now())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWhenTokenSignatureIsInvalid() throws Exception {
        mockActiveCreatorSession();
        String signedToken = signedAccessToken("5", "10", Instant.now().plusSeconds(300));
        String[] tokenParts = signedToken.split("\\.");
        byte[] signature = Base64.getUrlDecoder().decode(tokenParts[2]);
        signature[0] ^= 1;
        String accessToken = tokenParts[0] + "." + tokenParts[1] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(signature);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWhenTokenIsNotYetValid() throws Exception {
        mockActiveCreatorSession();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("5")
                .claim("sessionId", SESSION_ID)
                .issuer(issuer)
                .issuedAt(Instant.now())
                .notBefore(Instant.now().plusSeconds(300))
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL, 10", "abc, 10", "5, NULL", "5, abc"}, nullValues = "NULL")
    public void shouldRejectCreatingSportsCenterWhenTokenIdentifiersAreInvalid(String subject, String sessionId)
            throws Exception {
        mockActiveCreatorSession();
        String accessToken = signedAccessToken(subject, sessionId, Instant.now().plusSeconds(300));

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWhenTokenUserDoesNotExist() throws Exception {
        AppUser user = new AppUser(5L, "user5", Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        String accessToken = jwtService.generateAccessToken(user, SESSION_ID);
        when(appUserRepository.findByIdForShare(5L)).thenReturn(Optional.empty());
        AppUserEntity sessionUser = new AppUserEntity(5L, "user5", "encoded-password", user.role());
        when(authSessionRepository.findByIdForShare(SESSION_ID))
                .thenReturn(Optional.of(new AuthSessionEntity(SESSION_ID, sessionUser, null)));

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "revoked", "another-user"})
    public void shouldRejectCreatingSportsCenterWhenTokenSessionIsInvalid(String sessionState) throws Exception {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        Optional<AuthSessionEntity> session = switch (sessionState) {
            case "missing" -> Optional.empty();
            case "revoked" -> Optional.of(new AuthSessionEntity(SESSION_ID, user, Instant.now().minusSeconds(60)));
            case "another-user" -> Optional.of(new AuthSessionEntity(SESSION_ID,
                    new AppUserEntity(6L, "user6", "encoded-password", Set.of(UserRole.USER)), null));
            default -> throw new IllegalArgumentException("Unknown session state: " + sessionState);
        };
        when(authSessionRepository.findByIdForShare(SESSION_ID)).thenReturn(session);
        String accessToken = jwtService.generateAccessToken(new AppUser(userId, "user5", user.getRoles()), SESSION_ID);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectPublicReadingWhenBearerTokenIsInvalid() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}", sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectCreatingSportsCenterWithoutToken() throws Exception {
        MockPart metadataPart = createMetadataPart();

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(metadataPart)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({"1, USER", "2, CENTER_ADMIN"})
    public void shouldRejectCreatingSportsCenterWhenRoleIsNotAllowed(Long userId, UserRole role) throws Exception {
        Set<UserRole> roles = EnumSet.of(UserRole.USER, role);
        AppUserEntity user = new AppUserEntity(userId, "user" + userId, "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(user);
        MockPart metadataPart = createMetadataPart();
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(metadataPart)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verify(appUserRepository).findByIdForShare(userId);
        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({"3, CENTER_CREATOR", "4, HEAD_ADMIN"})
    public void shouldAllowCreatingSportsCenterWhenRoleIsAllowed(Long userId, UserRole role) throws Exception {
        Set<UserRole> roles = Set.of(UserRole.USER, role);
        AppUserEntity user = new AppUserEntity(userId, "user" + userId, "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(user);
        SportsCenter createdCenter = mock(SportsCenter.class);
        when(createdCenter.city()).thenReturn(moscow());
        MockPart metadataPart = createMetadataPart();
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.create(any(), any(), anyLong())).thenReturn(createdCenter);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(metadataPart)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isCreated());

        verify(appUserRepository).findByIdForShare(userId);
        verify(sportsCenterService).create(any(), any(), eq(userId));
    }

    @Test
    public void shouldDenyCreationWithSameTokenWhenCreatorRoleIsRevoked() throws Exception {
        Long userId = 5L;
        Set<UserRole> creatorRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<UserRole> remainingRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserEntity creator = new AppUserEntity(userId, "user5", "encoded-password", creatorRoles);
        AppUserEntity centerAdmin = new AppUserEntity(userId, "user5", "encoded-password", remainingRoles);
        String accessToken = accessTokenForActiveSession(creator);
        SportsCenter createdCenter = mock(SportsCenter.class);
        when(createdCenter.city()).thenReturn(moscow());
        when(appUserRepository.findByIdForShare(userId))
                .thenReturn(Optional.of(creator))
                .thenReturn(Optional.of(centerAdmin));
        when(sportsCenterService.create(any(), any(), anyLong())).thenReturn(createdCenter);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isCreated());
        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(createMetadataPart())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verify(sportsCenterService).create(any(), any(), eq(userId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH", "DELETE"})
    public void shouldRejectSportsCenterMutationWithoutToken(String method) throws Exception {
        UUID sportsCenterId = UUID.randomUUID();

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({"PATCH, USER", "DELETE, USER", "DELETE, CENTER_ADMIN"})
    public void shouldRejectSportsCenterMutationWhenRoleIsNotAllowed(String method, UserRole role)
            throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        Set<UserRole> roles = EnumSet.of(UserRole.USER, role);
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({"PATCH, HEAD_ADMIN, 200", "PATCH, CENTER_CREATOR, 200", "PATCH, CENTER_ADMIN, 200",
            "DELETE, HEAD_ADMIN, 204", "DELETE, CENTER_CREATOR, 204"})
    public void shouldAllowSportsCenterMutationWhenRoleIsAllowed(String method, UserRole role, int expectedStatus)
            throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password",
                Set.of(UserRole.USER, role));
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        if (method.equals("PATCH")) {
            SportsCenter sportsCenter = mock(SportsCenter.class);
            when(sportsCenter.city()).thenReturn(moscow());
            when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION), eq(5L)))
                    .thenReturn(sportsCenter);
        }

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatus));

        verifySportsCenterMutation(method, sportsCenterId);
    }

    @ParameterizedTest
    @CsvSource({"PATCH, 200, 200", "DELETE, 204, 403"})
    public void shouldUseRemainingRolesForSportsCenterRoutesWhenCreatorRoleIsRevoked(
            String method, int expectedStatus, int expectedStatusAfterRevocation) throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        Set<UserRole> creatorRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<UserRole> remainingRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserEntity creator = new AppUserEntity(userId, "user5", "encoded-password", creatorRoles);
        AppUserEntity centerAdmin = new AppUserEntity(userId, "user5", "encoded-password", remainingRoles);
        String accessToken = accessTokenForActiveSession(creator);
        when(appUserRepository.findByIdForShare(userId))
                .thenReturn(Optional.of(creator))
                .thenReturn(Optional.of(centerAdmin));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        if (method.equals("PATCH")) {
            SportsCenter sportsCenter = mock(SportsCenter.class);
            when(sportsCenter.city()).thenReturn(moscow());
            when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION), eq(5L)))
                    .thenReturn(sportsCenter);
        }

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatus));
        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatusAfterRevocation));

        if (method.equals("PATCH")) {
            verify(sportsCenterService, times(2)).patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION), eq(5L));
        } else {
            verifySportsCenterMutation(method, sportsCenterId);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /unknown",
            "PUT, /sports-centers/00000000-0000-0000-0000-000000000001",
            "GET, /error"
    })
    public void shouldReturnUnauthorizedWhenUnlistedRequestHasNoToken(String method, String path) throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(request(HttpMethod.valueOf(method), path)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(authService, sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /unknown, USER",
            "GET, /unknown, HEAD_ADMIN",
            "PUT, /sports-centers/00000000-0000-0000-0000-000000000001, USER",
            "PUT, /sports-centers/00000000-0000-0000-0000-000000000001, HEAD_ADMIN",
            "GET, /error, USER",
            "GET, /error, HEAD_ADMIN"
    })
    public void shouldReturnForbiddenWhenUnlistedRequestHasValidToken(String method, String path, UserRole role)
            throws Exception {
        Long userId = 5L;
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password", EnumSet.of(UserRole.USER, role));
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(authService, sportsCenterService);
    }

    @Test
    public void shouldAllowHeadRequestForExistingSportsCenterWithoutToken() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenter sportsCenter = mock(SportsCenter.class);
        when(sportsCenter.city()).thenReturn(moscow());
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.of(sportsCenter));

        assertDoesNotThrow(() -> mockMvc.perform(head("/sports-centers/{id}", sportsCenterId)))
                .andExpect(status().isOk());

        verify(sportsCenterService).get(sportsCenterId);
    }

    @Test
    public void shouldReturnNotFoundForHeadRequestWhenSportsCenterDoesNotExist() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> mockMvc.perform(head("/sports-centers/{id}", sportsCenterId)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));

        verify(sportsCenterService).get(sportsCenterId);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void shouldPreserveInternalServerErrorDuringErrorDispatch(boolean authenticated) throws Exception {
        int expectedStatus = 500;
        MockHttpServletRequestBuilder errorRequest = get("/error")
                .with(httpRequest -> { httpRequest.setDispatcherType(DispatcherType.ERROR); return httpRequest; })
                .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, expectedStatus)
                .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/sports-centers");
        if (authenticated) {
            Long userId = 5L;
            AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password", Set.of(UserRole.USER));
            String accessToken = accessTokenForActiveSession(user);
            when(appUserRepository.findByIdForShare(userId)).thenReturn(Optional.of(user));
            errorRequest.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }

        assertDoesNotThrow(() -> mockMvc.perform(errorRequest))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedStatus));

        verifyNoInteractions(authService, sportsCenterService);
    }

    private AbstractMockHttpServletRequestBuilder<?> sportsCenterRequest(String method, UUID sportsCenterId) {
        AbstractMockHttpServletRequestBuilder<?> request;
        if (method.equals("PATCH")) {
            MockPart metadataPart = new MockPart("metadata", "{\"name\":\"Updated Center\"}".getBytes());
            metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            request = multipart(HttpMethod.PATCH, "/sports-centers/{id}", sportsCenterId).part(metadataPart);
        } else {
            request = delete("/sports-centers/{id}", sportsCenterId);
        }
        return request.header(HttpHeaders.IF_MATCH, ENTITY_TAG);
    }

    private void verifySportsCenterMutation(String method, UUID sportsCenterId) throws Exception {
        if (method.equals("PATCH")) {
            verify(sportsCenterService).patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION), eq(5L));
            verify(sportsCenterService, never()).delete(any(), any(), anyLong());
        } else {
            verify(sportsCenterService).delete(sportsCenterId, EXPECTED_VERSION, 5L);
            verify(sportsCenterService, never()).patch(any(), any(), any(), any(), anyLong());
        }
    }

    private void mockActiveCreatorSession() {
        AppUserEntity user = new AppUserEntity(5L, "user5", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        when(appUserRepository.findByIdForShare(5L)).thenReturn(Optional.of(user));
        when(authSessionRepository.findByIdForShare(SESSION_ID))
                .thenReturn(Optional.of(new AuthSessionEntity(SESSION_ID, user, null)));
    }

    private String signedAccessToken(String subject, String sessionId, Instant expiresAt) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(expiresAt.minusSeconds(600))
                .expiresAt(expiresAt);
        if (subject != null) {
            claims.subject(subject);
        }
        if (sessionId != null) {
            claims.claim("sessionId", sessionId);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private String accessTokenForActiveSession(AppUserEntity user) {
        AuthSessionEntity session = new AuthSessionEntity(SESSION_ID, user, null);
        when(authSessionRepository.findByIdForShare(SESSION_ID)).thenReturn(Optional.of(session));
        AppUser appUser = new AppUser(user.getId(), user.getUsername(), user.getRoles());
        return jwtService.generateAccessToken(appUser, SESSION_ID);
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
