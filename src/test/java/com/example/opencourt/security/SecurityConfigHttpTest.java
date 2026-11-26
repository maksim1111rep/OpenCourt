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
import com.example.opencourt.sportscenters.controller.SportsCenterController;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.user.AppUserRepository;
import com.example.opencourt.user.model.AppUser;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockPart;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, SportsCenterController.class})
@Import({SecurityConfig.class, DatabaseJwtAuthoritiesConverter.class, JwtIdExtractor.class, JwtService.class})
@ActiveProfiles("test")
public class SecurityConfigHttpTest {

    private static final Long SESSION_ID = 10L;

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
