package com.example.opencourt.security;

import com.example.opencourt.auth.controller.AuthController;
import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.repository.AuthSessionRepository;
import com.example.opencourt.auth.service.AuthService;
import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.example.opencourt.sportscenters.controller.SportsCenterController;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.user.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, SportsCenterController.class})
@Import({SecurityConfig.class, DatabaseJwtAuthoritiesConverter.class})
@ActiveProfiles("test")
public class SecurityConfigHttpTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
}
