package com.example.opencourt.auth.controller;

import com.example.opencourt.auth.controller.request.LoginRequest;
import com.example.opencourt.auth.controller.request.RegisterRequest;
import com.example.opencourt.auth.controller.response.LoginResponse;
import com.example.opencourt.auth.exception.AccountVersionChangedException;
import com.example.opencourt.auth.exception.InvalidRefreshTokenException;
import com.example.opencourt.auth.exception.ReusedRefreshTokenException;
import com.example.opencourt.auth.exception.UsernameAlreadyExistsException;
import com.example.opencourt.auth.service.AuthService;
import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = DatabaseJwtAuthoritiesConverter.class))
public class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @Test
    public void shouldReturnCreatedWithTokensWhenRegistrationSucceeds() throws Exception {
        RegisterRequest request = new RegisterRequest("user1", "password123");
        LoginResponse expectedResponse = new LoginResponse("access-token", "refresh-token", "Bearer");
        when(authService.register(request)).thenReturn(expectedResponse);

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").value(expectedResponse.accessToken()))
                .andExpect(jsonPath("$.refreshToken").value(expectedResponse.refreshToken()))
                .andExpect(jsonPath("$.tokenType").value(expectedResponse.tokenType()));

        verify(authService).register(request);
    }

    @ParameterizedTest
    @MethodSource("invalidRegistrationRequests")
    public void shouldReturnBadRequestWhenRegistrationDataIsInvalid(RegisterRequest request) throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    public void shouldReturnConflictWhenUsernameAlreadyExists() throws Exception {
        RegisterRequest request = new RegisterRequest("user1", "password123");
        String expectedDetail = "Username already exists";
        when(authService.register(request)).thenThrow(new UsernameAlreadyExistsException());

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(expectedDetail));

        verify(authService).register(request);
    }

    @Test
    public void shouldReturnOkWithTokensWhenLoginSucceeds() throws Exception {
        LoginRequest request = new LoginRequest("user1", "password123");
        LoginResponse expectedResponse = new LoginResponse("access-token", "refresh-token", "Bearer");
        when(authService.login(request)).thenReturn(expectedResponse);

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").value(expectedResponse.accessToken()))
                .andExpect(jsonPath("$.refreshToken").value(expectedResponse.refreshToken()))
                .andExpect(jsonPath("$.tokenType").value(expectedResponse.tokenType()));

        verify(authService).login(request);
    }

    @ParameterizedTest
    @MethodSource("invalidLoginCredentials")
    public void shouldReturnUnauthorizedWhenLoginCredentialsAreInvalid(LoginRequest request) throws Exception {
        String expectedDetail = "Invalid username or password";
        when(authService.login(request)).thenThrow(new BadCredentialsException(expectedDetail));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(expectedDetail));

        verify(authService).login(request);
    }

    @ParameterizedTest
    @MethodSource("invalidLoginRequests")
    public void shouldReturnBadRequestWhenLoginDataIsInvalid(LoginRequest request) throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    public void shouldReturnUnauthorizedWhenAccountVersionConflictReachesController() throws Exception {
        LoginRequest request = new LoginRequest("user1", "password123");
        String expectedDetail = "Invalid username or password";
        when(authService.login(request)).thenThrow(new AccountVersionChangedException());

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(expectedDetail));
    }

    @Test
    public void shouldReturnOkWithTokensWhenRefreshSucceeds() throws Exception {
        String refreshToken = "old-refresh-token";
        LoginResponse expectedResponse = new LoginResponse("access-token", "new-refresh-token", "Bearer");
        when(authService.refresh(refreshToken)).thenReturn(expectedResponse);

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("refreshToken", refreshToken)))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").value(expectedResponse.accessToken()))
                .andExpect(jsonPath("$.refreshToken").value(expectedResponse.refreshToken()))
                .andExpect(jsonPath("$.tokenType").value(expectedResponse.tokenType()));

        verify(authService).refresh(refreshToken);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{}",
            "{\"refreshToken\":null}",
            "{\"refreshToken\":\"\"}",
            "{\"refreshToken\":\" \"}",
            "\"refresh-token\"",
            "{"
    })
    public void shouldReturnBadRequestWhenRefreshBodyIsInvalid(String body) throws Exception {
        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @ParameterizedTest
    @MethodSource("rejectedRefreshTokens")
    public void shouldReturnUnauthorizedWhenRefreshIsRejected(RuntimeException exception, String expectedDetail)
            throws Exception {
        String refreshToken = "refresh-token";
        when(authService.refresh(refreshToken)).thenThrow(exception);

        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(expectedDetail));
    }

    @Test
    public void shouldReturnNoContentWhenLogoutSucceeds() throws Exception {
        String refreshToken = "refresh-token";

        assertDoesNotThrow(() -> mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("refreshToken", refreshToken)))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(authService).logout(refreshToken);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{}",
            "{\"refreshToken\":null}",
            "{\"refreshToken\":\"\"}",
            "{\"refreshToken\":\" \"}",
            "\"refresh-token\"",
            "{"
    })
    public void shouldReturnBadRequestWhenLogoutBodyIsInvalid(String body) throws Exception {
        mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @ParameterizedTest
    @MethodSource("rejectedRefreshTokens")
    public void shouldReturnUnauthorizedWhenLogoutIsRejected(RuntimeException exception, String expectedDetail)
            throws Exception {
        String refreshToken = "refresh-token";
        doThrow(exception).when(authService).logout(refreshToken);

        mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(expectedDetail));

        verify(authService).logout(refreshToken);
    }

    private static Stream<Arguments> rejectedRefreshTokens() {
        return Stream.of(
                Arguments.of(new InvalidRefreshTokenException(), "Invalid refresh token"),
                Arguments.of(new ReusedRefreshTokenException(), "Refresh token has already been used"));
    }

    private static Stream<Arguments> invalidRegistrationRequests() {
        return Stream.of(
                Arguments.of(new RegisterRequest(null, "password123")),
                Arguments.of(new RegisterRequest("", "password123")),
                Arguments.of(new RegisterRequest("user", "password123")),
                Arguments.of(new RegisterRequest("u".repeat(33), "password123")),
                Arguments.of(new RegisterRequest("user name", "password123")),
                Arguments.of(new RegisterRequest("user1", null)),
                Arguments.of(new RegisterRequest("user1", "")),
                Arguments.of(new RegisterRequest("user1", "pass123")),
                Arguments.of(new RegisterRequest("user1", "p".repeat(65))),
                Arguments.of(new RegisterRequest("user1", "password 123")));
    }

    private static Stream<Arguments> invalidLoginCredentials() {
        return Stream.of(
                Arguments.of(new LoginRequest("unknown", "password123")),
                Arguments.of(new LoginRequest("user1", "wrong-password")));
    }

    private static Stream<Arguments> invalidLoginRequests() {
        return Stream.of(
                Arguments.of(new LoginRequest(null, "password123")),
                Arguments.of(new LoginRequest("", "password123")),
                Arguments.of(new LoginRequest(" ", "password123")),
                Arguments.of(new LoginRequest("user1", null)),
                Arguments.of(new LoginRequest("user1", "")),
                Arguments.of(new LoginRequest("user1", " ")));
    }
}
