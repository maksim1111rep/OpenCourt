package com.example.opencourt.user.controller;

import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.service.UserRoleService;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.RoleNotRevocableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminUserController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = DatabaseJwtAuthoritiesConverter.class))
public class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserRoleService userRoleService;

    @MockitoBean
    private AdminSportsCenterService adminSportsCenterService;

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "HEAD_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    public void shouldReturnNoContentWhenRoleIsAdded(UserRole role) throws Exception {
        Long userId = 1L;
        String body = "{\"role\":\"" + role + "\"}";

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", userId)
                        .contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(userRoleService).addRole(userId, role);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"role\":null}", "{\"role\":\"UNKNOWN\"}", "{", ""})
    public void shouldReturnBadRequestWithoutCallingServiceWhenBodyIsInvalid(String body) throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/1/add-role")
                        .contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userRoleService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    public void shouldReturnBadRequestWithoutCallingServiceWhenUserIdIsInvalid(String userId) throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CENTER_CREATOR\"}")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userRoleService);
    }

    @Test
    public void shouldReturnNotFoundWhenUserDoesNotExist() throws Exception {
        Long userId = 1L;
        String expectedTitle = "User not found", expectedDetail = "Could not find user with id: 1";
        doThrow(new UserNotFoundException(userId)).when(userRoleService).addRole(userId, UserRole.CENTER_CREATOR);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CENTER_CREATOR\"}")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value(expectedTitle))
                .andExpect(jsonPath("$.detail").value(expectedDetail));
    }

    @Test
    public void shouldReturnBadRequestWhenRequestedRoleIsHeadAdmin() throws Exception {
        Long userId = 1L;
        String expectedTitle = "Role cannot be assigned";
        String expectedDetail = "Role cannot be assigned through this operation: HEAD_ADMIN";
        doThrow(new RoleNotAssignableException(UserRole.HEAD_ADMIN))
                .when(userRoleService).addRole(userId, UserRole.HEAD_ADMIN);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/users/{userId}/add-role", userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"HEAD_ADMIN\"}")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value(expectedTitle))
                .andExpect(jsonPath("$.detail").value(expectedDetail));
    }

    @Test
    public void shouldReturnNoContentWhenRoleIsRemoved() throws Exception {
        Long userId = 1L;

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        userId, UserRole.CENTER_CREATOR)))
                .andExpectAll(status().isNoContent(), content().string(""));

        verify(userRoleService).removeRole(userId, UserRole.CENTER_CREATOR);
    }

    @Test
    public void shouldReturnBadRequestWhenRoleCannotBeRevoked() throws Exception {
        Long userId = 1L;
        String expectedTitle = "Role cannot be revoked";
        String expectedDetail = "Role cannot be revoked through this operation: HEAD_ADMIN";
        doThrow(new RoleNotRevocableException(UserRole.HEAD_ADMIN))
                .when(userRoleService).removeRole(userId, UserRole.HEAD_ADMIN);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        userId, UserRole.HEAD_ADMIN)))
                .andExpectAll(status().isBadRequest(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(400), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNKNOWN", "center_creator"})
    public void shouldReturnBadRequestWithoutCallingServiceWhenRoleIsInvalid(String role) throws Exception {
        Long userId = 1L;

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}", userId, role)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userRoleService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    public void shouldReturnBadRequestWithoutCallingServiceWhenRevocationUserIdIsInvalid(String userId)
            throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        userId, UserRole.CENTER_CREATOR)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userRoleService);
    }

    @Test
    public void shouldReturnNotFoundWhenRevocationTargetDoesNotExist() throws Exception {
        Long userId = 1L;
        String expectedTitle = "User not found", expectedDetail = "Could not find user with id: 1";
        doThrow(new UserNotFoundException(userId)).when(userRoleService).removeRole(userId, UserRole.CENTER_CREATOR);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/admin/users/{userId}/roles/{role}",
                        userId, UserRole.CENTER_CREATOR)))
                .andExpectAll(status().isNotFound(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(404), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));
    }
}
