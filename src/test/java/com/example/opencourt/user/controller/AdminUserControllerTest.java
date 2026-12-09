package com.example.opencourt.user.controller;

import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.example.opencourt.auth.service.JwtIdExtractor;
import com.example.opencourt.sportscenters.controller.etag.InvalidEntityTagException;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.response.AdminSportsCenterResponse;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.model.Court;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DayScheduleDayOff;
import com.example.opencourt.sportscenters.model.DayScheduleOpen24Hours;
import com.example.opencourt.sportscenters.model.DayScheduleWorkDay;
import com.example.opencourt.sportscenters.model.Photo;
import com.example.opencourt.sportscenters.model.TimeRange;
import com.example.opencourt.sportscenters.model.WeekSchedule;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.service.UserRoleService;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.RoleNotRevocableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    @MockitoBean
    private VersionEntityTagCodec versionEntityTagCodec;

    @MockitoBean
    private JwtIdExtractor jwtIdExtractor;

    @Test
    public void shouldReturnSportsCenterWhenCenterExists() throws Exception {
        UUID centerId = UUID.randomUUID();
        AdminSportsCenterResponse response = sportsCenterResponse(centerId);
        String expectedName = "Center";
        when(adminSportsCenterService.get(centerId)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/{id}", centerId)
                        .principal(headAdminAuthentication())))
                .andExpectAll(status().isOk(), content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON),
                        jsonPath("$.id").value(centerId.toString()), jsonPath("$.name").value(expectedName));

        verify(adminSportsCenterService).get(centerId);
    }

    @Test
    public void shouldReturnNotFoundWhenSportsCenterDoesNotExist() throws Exception {
        UUID centerId = UUID.randomUUID();
        String expectedTitle = "Sports center not found";
        String expectedDetail = "Could not find SportsCenter with id: " + centerId;
        when(adminSportsCenterService.get(centerId)).thenThrow(new SportsCenterNotFoundException(centerId));

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/{id}", centerId)
                        .principal(headAdminAuthentication())))
                .andExpectAll(status().isNotFound(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(404), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(adminSportsCenterService).get(centerId);
    }

    @Test
    public void shouldReturnNoContentWhenCenterIsApproved() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, expectedVersion = 5L;
        String entityTag = "\"5\"";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        when(jwtIdExtractor.extractUserId(authentication.getToken())).thenReturn(userId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isNoContent(), content().string(""));

        InOrder dependencies = inOrder(versionEntityTagCodec, jwtIdExtractor, adminSportsCenterService);
        dependencies.verify(versionEntityTagCodec).parseVersion(entityTag);
        dependencies.verify(jwtIdExtractor).extractUserId(authentication.getToken());
        dependencies.verify(adminSportsCenterService).approve(centerId, expectedVersion, userId);
    }

    @Test
    public void shouldReturnBadRequestWithoutCallingServiceWhenApprovalEntityTagIsInvalid() throws Exception {
        UUID centerId = UUID.randomUUID();
        String entityTag = "5", expectedTitle = "Invalid entity tag";
        String expectedDetail = "Entity tag must contain one quoted non-negative version";
        when(versionEntityTagCodec.parseVersion(entityTag)).thenThrow(new InvalidEntityTagException());

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(headAdminAuthentication())))
                .andExpectAll(status().isBadRequest(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(400), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verifyNoInteractions(jwtIdExtractor, adminSportsCenterService);
    }

    @Test
    public void shouldReturnNotFoundWhenApprovalTargetDoesNotExist() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, expectedVersion = 5L;
        String entityTag = "\"5\"", expectedTitle = "Sports center not found";
        String expectedDetail = "Could not find SportsCenter with id: " + centerId;
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        when(jwtIdExtractor.extractUserId(authentication.getToken())).thenReturn(userId);
        doThrow(new SportsCenterNotFoundException(centerId))
                .when(adminSportsCenterService).approve(centerId, expectedVersion, userId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isNotFound(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(404), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        InOrder dependencies = inOrder(versionEntityTagCodec, jwtIdExtractor, adminSportsCenterService);
        dependencies.verify(versionEntityTagCodec).parseVersion(entityTag);
        dependencies.verify(jwtIdExtractor).extractUserId(authentication.getToken());
        dependencies.verify(adminSportsCenterService).approve(centerId, expectedVersion, userId);
    }

    @Test
    public void shouldReturnPreconditionRequiredWhenApprovalEntityTagIsMissing() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L;
        String expectedTitle = "Sport center version required", expectedDetail = "Sports center version is required";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(null)).thenReturn(null);
        when(jwtIdExtractor.extractUserId(authentication.getToken())).thenReturn(userId);
        doThrow(new SportsCenterVersionRequiredException())
                .when(adminSportsCenterService).approve(centerId, null, userId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .principal(authentication)))
                .andExpectAll(status().is(428),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(428), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        InOrder dependencies = inOrder(versionEntityTagCodec, jwtIdExtractor, adminSportsCenterService);
        dependencies.verify(versionEntityTagCodec).parseVersion(null);
        dependencies.verify(jwtIdExtractor).extractUserId(authentication.getToken());
        dependencies.verify(adminSportsCenterService).approve(centerId, null, userId);
    }

    @Test
    public void shouldReturnPreconditionFailedWhenApprovalVersionIsStale() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long userId = 1L, expectedVersion = 5L;
        String entityTag = "\"5\"", expectedTitle = "Sport center version conflict";
        String expectedDetail = "Sports center was changed while you were editing it";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        when(jwtIdExtractor.extractUserId(authentication.getToken())).thenReturn(userId);
        doThrow(new SportsCenterVersionConflictException())
                .when(adminSportsCenterService).approve(centerId, expectedVersion, userId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isPreconditionFailed(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(412), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        InOrder dependencies = inOrder(versionEntityTagCodec, jwtIdExtractor, adminSportsCenterService);
        dependencies.verify(versionEntityTagCodec).parseVersion(entityTag);
        dependencies.verify(jwtIdExtractor).extractUserId(authentication.getToken());
        dependencies.verify(adminSportsCenterService).approve(centerId, expectedVersion, userId);
    }

    @Test
    public void shouldReturnBadRequestWithoutCallingDependenciesWhenApprovalCenterIdIsInvalid() throws Exception {
        String centerId = "not-a-uuid", entityTag = "\"5\"";

        assertDoesNotThrow(() -> mockMvc.perform(post("/admin/sports-centers/{id}/approve", centerId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(headAdminAuthentication())))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(versionEntityTagCodec, jwtIdExtractor, adminSportsCenterService);
    }

    @Test
    public void shouldReturnPendingCentersWhenPageParametersAreProvided() throws Exception {
        int pageNumber = 1, pageSize = 2, expectedTotalPages = 3;
        long totalElements = 5;
        UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID();
        String name1 = "Center 1", city1 = "Moscow", address1 = "Lenina 1", phone1 = "+79001234567";
        String name2 = "Center 2", city2 = "Saint Petersburg", address2 = "Nevsky 1", phone2 = "+79001234568";
        Long ownerId1 = 5L, ownerId2 = 6L;
        List<PendingSportsCenterResponse> pendingCenters = List.of(
                new PendingSportsCenterResponse(id1, name1, city1, address1, phone1, ownerId1),
                new PendingSportsCenterResponse(id2, name2, city2, address2, phone2, ownerId2));
        Page<PendingSportsCenterResponse> pendingPage =
                new PageImpl<>(pendingCenters, PageRequest.of(pageNumber, pageSize), totalElements);
        when(adminSportsCenterService.getPendingCenters(pageNumber, pageSize)).thenReturn(pendingPage);

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .param("page", Integer.toString(pageNumber)).param("size", Integer.toString(pageSize))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content.length()").value(pageSize))
                .andExpect(jsonPath("$.content[0].id").value(id1.toString()))
                .andExpect(jsonPath("$.content[0].name").value(name1))
                .andExpect(jsonPath("$.content[0].city").value(city1))
                .andExpect(jsonPath("$.content[0].address").value(address1))
                .andExpect(jsonPath("$.content[0].phone").value(phone1))
                .andExpect(jsonPath("$.content[0].ownerId").value(ownerId1))
                .andExpect(jsonPath("$.content[1].id").value(id2.toString()))
                .andExpect(jsonPath("$.content[1].name").value(name2))
                .andExpect(jsonPath("$.content[1].city").value(city2))
                .andExpect(jsonPath("$.content[1].address").value(address2))
                .andExpect(jsonPath("$.content[1].phone").value(phone2))
                .andExpect(jsonPath("$.content[1].ownerId").value(ownerId2))
                .andExpect(jsonPath("$.number").value(pageNumber))
                .andExpect(jsonPath("$.size").value(pageSize))
                .andExpect(jsonPath("$.totalElements").value(totalElements))
                .andExpect(jsonPath("$.totalPages").value(expectedTotalPages));

        verify(adminSportsCenterService).getPendingCenters(pageNumber, pageSize);
    }

    @Test
    public void shouldUseDefaultPageParametersWhenGettingPendingCenters() throws Exception {
        int expectedPageNumber = 0, expectedPageSize = 20;
        Page<PendingSportsCenterResponse> pendingPage =
                Page.empty(PageRequest.of(expectedPageNumber, expectedPageSize));
        when(adminSportsCenterService.getPendingCenters(expectedPageNumber, expectedPageSize)).thenReturn(pendingPage);

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        verify(adminSportsCenterService).getPendingCenters(expectedPageNumber, expectedPageSize);
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "0, 100"})
    public void shouldAcceptBoundaryPageParametersWhenGettingPendingCenters(int pageNumber, int pageSize)
            throws Exception {
        Page<PendingSportsCenterResponse> pendingPage = Page.empty(PageRequest.of(pageNumber, pageSize));
        when(adminSportsCenterService.getPendingCenters(pageNumber, pageSize)).thenReturn(pendingPage);

        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .param("page", Integer.toString(pageNumber)).param("size", Integer.toString(pageSize))))
                .andExpect(status().isOk());

        verify(adminSportsCenterService).getPendingCenters(pageNumber, pageSize);
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "0, 101", "abc, 20", "0, abc"})
    public void shouldReturnBadRequestWithoutCallingServiceWhenPendingPageParametersAreInvalid(String page, String size)
            throws Exception {
        assertDoesNotThrow(() -> mockMvc.perform(get("/admin/sports-centers/pending")
                        .param("page", page).param("size", size)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(adminSportsCenterService);
    }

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

    private AdminSportsCenterResponse sportsCenterResponse(UUID centerId) {
        TimeRange timeRange = new TimeRange(UUID.randomUUID(), LocalTime.of(9, 0), LocalTime.of(18, 0));
        WeekSchedule weekSchedule = new WeekSchedule(Map.of(
                DayOfWeek.MONDAY, new DayScheduleWorkDay(UUID.randomUUID(), List.of(timeRange)),
                DayOfWeek.TUESDAY, new DayScheduleOpen24Hours(UUID.randomUUID()),
                DayOfWeek.WEDNESDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.THURSDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.FRIDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SATURDAY, new DayScheduleDayOff(UUID.randomUUID()),
                DayOfWeek.SUNDAY, new DayScheduleDayOff(UUID.randomUUID())));
        List<Photo> photos = List.of(
                new Photo(UUID.randomUUID(), "photo1.jpg", "image/jpeg", 1024L, (short) 1),
                new Photo(UUID.randomUUID(), "photo2.png", "image/png", 2048L, (short) 2));
        List<Court> courts = List.of(
                new Court(UUID.randomUUID(), "Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                        CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY, photos),
                new Court(UUID.randomUUID(), "Court 2", (short) 2, CourtType.OUTDOOR, CourtConfiguration.ONE_HOOP,
                        CourtMaterial.RUBBER, false, (short) 295, CourtMarking.MULTI_SPORT, List.of()));
        return new AdminSportsCenterResponse(centerId, 5L, false, 10L, "Center", "Moscow", "Lenina 1",
                weekSchedule, "+79001234567", courts);
    }

    private JwtAuthenticationToken headAdminAuthentication() {
        Jwt jwt = Jwt.withTokenValue("access-token").header("alg", "HS256").subject("1").build();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_HEAD_ADMIN")));
    }
}
