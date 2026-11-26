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
import com.example.opencourt.sportscenters.controller.SportsCenterController;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.user.AppUserRepository;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockPart;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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

@WebMvcTest({AuthController.class, SportsCenterController.class})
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

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private SportsCenterService sportsCenterService;

    @MockitoBean
    private VersionEntityTagCodec versionEntityTagCodec;

    @MockitoBean
    private AppUserRepository appUserRepository;

    @MockitoBean
    private AuthSessionRepository authSessionRepository;

    @MockitoBean
    private UserDetailsService userDetailsService;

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
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(metadataPart)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verify(appUserRepository).findById(userId);
        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({"3, CENTER_CREATOR", "4, HEAD_ADMIN"})
    public void shouldAllowCreatingSportsCenterWhenRoleIsAllowed(Long userId, UserRole role) throws Exception {
        Set<UserRole> roles = Set.of(UserRole.USER, role);
        AppUserEntity user = new AppUserEntity(userId, "user" + userId, "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(user);
        SportsCenter createdCenter = mock(SportsCenter.class);
        MockPart metadataPart = createMetadataPart();
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.create(any(), any(), anyLong())).thenReturn(createdCenter);

        assertDoesNotThrow(() -> mockMvc.perform(multipart("/sports-centers").part(metadataPart)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isCreated());

        verify(appUserRepository).findById(userId);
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
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(creator)).thenReturn(Optional.of(centerAdmin));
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
    @CsvSource({"PATCH, USER", "DELETE, USER", "PATCH, CENTER_ADMIN", "DELETE, CENTER_ADMIN"})
    public void shouldRejectSportsCenterMutationWhenOwnerRoleIsNotAllowed(String method, UserRole role)
            throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        Set<UserRole> roles = EnumSet.of(UserRole.USER, role);
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.getOwnerId(sportsCenterId)).thenReturn(userId);

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sportsCenterService);
    }

    @ParameterizedTest
    @CsvSource({"PATCH, 200", "DELETE, 204"})
    public void shouldAllowSportsCenterMutationWhenCreatorOwnsCenter(String method, int expectedStatus)
            throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.getOwnerId(sportsCenterId)).thenReturn(userId);
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION)))
                .thenReturn(mock(SportsCenter.class));

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatus));

        verifySportsCenterMutation(method, sportsCenterId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH", "DELETE"})
    public void shouldRejectSportsCenterMutationWhenCreatorDoesNotOwnCenter(String method) throws Exception {
        Long userId = 5L;
        Long ownerId = 6L;
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.getOwnerId(sportsCenterId)).thenReturn(ownerId);

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoSportsCenterMutation();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH", "DELETE"})
    public void shouldRejectSportsCenterMutationWhenCenterHasNoOwner(String method) throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password",
                Set.of(UserRole.USER, UserRole.CENTER_CREATOR));
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.getOwnerId(sportsCenterId)).thenReturn(null);

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoSportsCenterMutation();
    }

    @ParameterizedTest
    @CsvSource({
            "PATCH, false, 5, 200",
            "PATCH, false, 6, 200",
            "PATCH, true, 5, 200",
            "PATCH, true, 6, 200",
            "DELETE, false, 5, 204",
            "DELETE, false, 6, 204",
            "DELETE, true, 5, 204",
            "DELETE, true, 6, 204"
    })
    public void shouldAllowAdminSportsCenterMutationRegardlessOfOwnershipAndCreatorRole(
            String method, boolean hasCreatorRole, Long ownerId, int expectedStatus) throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        Set<UserRole> roles = EnumSet.of(UserRole.USER, UserRole.HEAD_ADMIN);
        if (hasCreatorRole) {
            roles.add(UserRole.CENTER_CREATOR);
        }
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password", roles);
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.getOwnerId(sportsCenterId)).thenReturn(ownerId);
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION)))
                .thenReturn(mock(SportsCenter.class));

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatus));

        verifySportsCenterMutation(method, sportsCenterId);
    }

    @ParameterizedTest
    @CsvSource({
            "PATCH, CENTER_CREATOR, 404",
            "PATCH, HEAD_ADMIN, 404",
            "DELETE, CENTER_CREATOR, 204",
            "DELETE, HEAD_ADMIN, 204"
    })
    public void shouldHandleMissingSportsCenterWhenRoleIsAllowed(String method, UserRole role, int expectedStatus)
            throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        AppUserEntity user = new AppUserEntity(userId, "user5", "encoded-password", Set.of(UserRole.USER, role));
        String accessToken = accessTokenForActiveSession(user);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sportsCenterService.getOwnerId(sportsCenterId))
                .thenThrow(new SportsCenterNotFoundException(sportsCenterId));
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION)))
                .thenThrow(new SportsCenterNotFoundException(sportsCenterId));

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest
    @CsvSource({"PATCH, 200", "DELETE, 204"})
    public void shouldRejectSportsCenterMutationWithSameTokenWhenCreatorRoleIsRevoked(String method, int expectedStatus)
            throws Exception {
        Long userId = 5L;
        UUID sportsCenterId = UUID.randomUUID();
        Set<UserRole> creatorRoles = Set.of(UserRole.USER, UserRole.CENTER_CREATOR, UserRole.CENTER_ADMIN);
        Set<UserRole> remainingRoles = Set.of(UserRole.USER, UserRole.CENTER_ADMIN);
        AppUserEntity creator = new AppUserEntity(userId, "user5", "encoded-password", creatorRoles);
        AppUserEntity centerAdmin = new AppUserEntity(userId, "user5", "encoded-password", remainingRoles);
        String accessToken = accessTokenForActiveSession(creator);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(creator)).thenReturn(Optional.of(centerAdmin));
        when(sportsCenterService.getOwnerId(sportsCenterId)).thenReturn(userId);
        when(versionEntityTagCodec.parseVersion(ENTITY_TAG)).thenReturn(EXPECTED_VERSION);
        when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION)))
                .thenReturn(mock(SportsCenter.class));

        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().is(expectedStatus));
        assertDoesNotThrow(() -> mockMvc.perform(sportsCenterRequest(method, sportsCenterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifySportsCenterMutation(method, sportsCenterId);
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
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(authService, sportsCenterService);
    }

    @Test
    public void shouldAllowHeadRequestForExistingSportsCenterWithoutToken() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenter sportsCenter = mock(SportsCenter.class);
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
            when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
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
            verify(sportsCenterService).patch(eq(sportsCenterId), any(), any(), eq(EXPECTED_VERSION));
            verify(sportsCenterService, never()).delete(any(), any());
        } else {
            verify(sportsCenterService).delete(sportsCenterId, EXPECTED_VERSION);
            verify(sportsCenterService, never()).patch(any(), any(), any(), any());
        }
    }

    private void verifyNoSportsCenterMutation() throws Exception {
        verify(sportsCenterService, never()).patch(any(), any(), any(), any());
        verify(sportsCenterService, never()).delete(any(), any());
    }

    private String accessTokenForActiveSession(AppUserEntity user) {
        AuthSessionEntity session = new AuthSessionEntity(SESSION_ID, user, null);
        when(authSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));
        AppUser appUser = new AppUser(user.getId(), user.getUsername(), user.getRoles());
        return jwtService.generateAccessToken(appUser, SESSION_ID);
    }

    private MockPart createMetadataPart() {
        List<CreateDayScheduleRequest> weekSchedule = Arrays.stream(DayOfWeek.values())
                .map(day -> new CreateDayScheduleRequest(day, DayType.DAY_OFF, List.of()))
                .toList();
        CreateSportsCenterRequest request = new CreateSportsCenterRequest(
                "Center", "Moscow", "Lenina 1", weekSchedule, "+79001234567", List.of());
        MockPart metadataPart = new MockPart("metadata", objectMapper.writeValueAsBytes(request));
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return metadataPart;
    }
}
