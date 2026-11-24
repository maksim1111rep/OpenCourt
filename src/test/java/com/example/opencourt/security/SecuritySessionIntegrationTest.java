package com.example.opencourt.security;

import com.example.opencourt.auth.controller.request.LogoutRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.service.AuthService;
import com.example.opencourt.sportscenters.controller.request.create.CreateDayScheduleRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.storage.StorageService;
import com.example.opencourt.user.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @MockitoBean
    private StorageService storageService;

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
