package com.example.opencourt.sportscenters.controller;

import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.example.opencourt.auth.service.JwtIdExtractor;
import com.example.opencourt.cities.service.exception.CityNotFoundException;
import com.example.opencourt.sportscenters.controller.etag.InvalidEntityTagException;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.controller.request.create.*;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DayType;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.service.exception.CenterOwnerAdminAssignmentException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.controller.response.AppUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.example.opencourt.cities.CityFixtures.moscow;
import static com.example.opencourt.cities.CityFixtures.moscowId;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = SportsCenterController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = DatabaseJwtAuthoritiesConverter.class))
@Import({PatchFieldValidatorConfig.class, PatchFieldValueExtractor.class})
public class SportsCenterControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private SportsCenterService sportsCenterService;

    @MockitoBean
    private VersionEntityTagCodec versionEntityTagCodec;

    @MockitoBean
    private JwtIdExtractor jwtIdExtractor;

    @Test
    public void shouldReturnNoContentWhenAdminIsAssigned() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long assignedUserId = 10L, requestingUserId = 5L, expectedVersion = 5L;
        String entityTag = "\"5\"";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isNoContent(), content().string(""));

        InOrder dependencies = inOrder(versionEntityTagCodec, jwtIdExtractor, sportsCenterService);
        dependencies.verify(versionEntityTagCodec).parseVersion(entityTag);
        dependencies.verify(jwtIdExtractor).extractUserId(authentication.getToken());
        dependencies.verify(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion,
                requestingUserId);
    }

    @Test
    public void shouldReturnBadRequestWhenAssignmentCenterIdIsInvalid() throws Exception {
        String centerId = "not-a-uuid", entityTag = "\"5\"";
        JwtAuthenticationToken authentication = headAdminAuthentication();

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(versionEntityTagCodec, jwtIdExtractor, sportsCenterService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"userId\":null}", "{\"userId\":\"abc\"}", "{\"userId\":9223372036854775808}",
            "{", "", "null", "{\"userId\":10,\"unexpected\":1}"})
    public void shouldReturnBadRequestWhenAssignmentBodyIsInvalid(String body) throws Exception {
        UUID centerId = UUID.randomUUID();
        String entityTag = "\"5\"";
        JwtAuthenticationToken authentication = headAdminAuthentication();

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(versionEntityTagCodec, jwtIdExtractor, sportsCenterService);
    }

    @Test
    public void shouldMapInvalidEntityTagExceptionToBadRequest() throws Exception {
        UUID centerId = UUID.randomUUID();
        String entityTag = "5", expectedTitle = "Invalid entity tag";
        String expectedDetail = "Entity tag must contain one quoted non-negative version";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenThrow(new InvalidEntityTagException());

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isBadRequest(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(400), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verifyNoInteractions(jwtIdExtractor, sportsCenterService);
    }

    @Test
    public void shouldMapSportsCenterVersionRequiredExceptionToPreconditionRequired() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long assignedUserId = 10L, requestingUserId = 5L;
        String expectedTitle = "Sport center version required", expectedDetail = "Sports center version is required";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(null)).thenReturn(null);
        doThrow(new SportsCenterVersionRequiredException())
                .when(sportsCenterService).assignAdmin(centerId, assignedUserId, null, requestingUserId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}").principal(authentication)))
                .andExpectAll(status().isPreconditionRequired(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(428), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(null);
        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, null, requestingUserId);
    }

    @Test
    public void shouldMapSportsCenterVersionConflictExceptionToPreconditionFailed() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long assignedUserId = 10L, requestingUserId = 5L, expectedVersion = 5L;
        String entityTag = "\"5\"", expectedTitle = "Sport center version conflict";
        String expectedDetail = "Sports center was changed while you were editing it";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        doThrow(new SportsCenterVersionConflictException())
                .when(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isPreconditionFailed(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(412), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);
    }

    @Test
    public void shouldMapSportsCenterNotFoundExceptionToNotFound() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long assignedUserId = 10L, requestingUserId = 5L, expectedVersion = 5L;
        String entityTag = "\"5\"", expectedTitle = "Sports center not found";
        String expectedDetail = "Could not find SportsCenter with id: " + centerId;
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        doThrow(new SportsCenterNotFoundException(centerId))
                .when(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isNotFound(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(404), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);
    }

    @Test
    public void shouldReturnBadRequestWhenAssignedUserDoesNotExist() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long assignedUserId = 10L, requestingUserId = 5L, expectedVersion = 5L;
        String entityTag = "\"5\"", expectedTitle = "User not found";
        String expectedDetail = "Could not find user with id: 10";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        doThrow(new UserNotFoundException(assignedUserId))
                .when(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isBadRequest(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(400), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);
    }

    @Test
    public void shouldMapCenterOwnerAdminAssignmentExceptionToConflict() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long assignedUserId = 10L, requestingUserId = 5L, expectedVersion = 5L;
        String entityTag = "\"5\"", expectedTitle = "Center owner cannot be assigned as administrator";
        String expectedDetail = "Sports center owner cannot be assigned as an administrator of their own center";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        doThrow(new CenterOwnerAdminAssignmentException())
                .when(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);

        assertDoesNotThrow(() -> mockMvc.perform(post("/sports-centers/{centerId}/assign-admin", centerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":10}")
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isConflict(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.status").value(409), jsonPath("$.title").value(expectedTitle),
                        jsonPath("$.detail").value(expectedDetail));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).assignAdmin(centerId, assignedUserId, expectedVersion, requestingUserId);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldCreateSportsCenterWhenValidData() throws Exception {
        UUID temporaryPhotoId1 = UUID.randomUUID();
        UUID temporaryPhotoId2 = UUID.randomUUID();
        LocalTime openingTime = LocalTime.of(9, 0);
        LocalTime closingTime = LocalTime.of(21, 0);
        List<CreateDayScheduleRequest> weekSchedule = List.of(
                new CreateDayScheduleRequest(
                        DayOfWeek.MONDAY, DayType.WORK_DAY,
                        List.of(new CreateTimeRangeRequest(openingTime, closingTime))),
                new CreateDayScheduleRequest(DayOfWeek.TUESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.WEDNESDAY, DayType.DAY_OFF, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.THURSDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(
                        DayOfWeek.FRIDAY, DayType.WORK_DAY,
                        List.of(new CreateTimeRangeRequest(openingTime, closingTime))),
                new CreateDayScheduleRequest(DayOfWeek.SATURDAY, DayType.OPEN_24_HOURS, List.of()),
                new CreateDayScheduleRequest(DayOfWeek.SUNDAY, DayType.DAY_OFF, List.of()));
        CreateCourtRequest courtRequest = new CreateCourtRequest(
                "Court", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                List.of(
                        new CreatePhotoRequest(temporaryPhotoId1, (short) 1),
                        new CreatePhotoRequest(temporaryPhotoId2, (short) 2)));
        CreateSportsCenterRequest request = new CreateSportsCenterRequest(
                "Center", moscowId(), "Lenina 1", weekSchedule, "+79001234567", List.of(courtRequest));

        byte[] photoBytes1 = new byte[]{1, 2, 3};
        byte[] photoBytes2 = new byte[]{4, 5, 6};
        String photoFileName1 = "photo1.jpg";
        String photoFileName2 = "photo2.png";
        MockPart metadataPart = new MockPart("metadata", objectMapper.writeValueAsBytes(request));
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        MockMultipartFile photoFile1 = new MockMultipartFile(temporaryPhotoId1.toString(), photoFileName1,
                MediaType.IMAGE_JPEG_VALUE, photoBytes1);
        MockMultipartFile photoFile2 = new MockMultipartFile(temporaryPhotoId2.toString(), photoFileName2,
                MediaType.IMAGE_PNG_VALUE, photoBytes2);

        UUID createdSportsCenterId = UUID.randomUUID();
        Long ownerId = 5L;
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject(ownerId.toString()).build();
        SportsCenter createdSportsCenter = mock(SportsCenter.class);
        when(createdSportsCenter.id()).thenReturn(createdSportsCenterId);
        when(createdSportsCenter.city()).thenReturn(moscow());
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(ownerId);
        when(sportsCenterService.create(any(CreateSportsCenterRequest.class), any(MultiValueMap.class), eq(ownerId)))
                .thenReturn(createdSportsCenter);

        mockMvc.perform(multipart("/sports-centers")
                        .part(metadataPart)
                        .file(photoFile1)
                        .file(photoFile2)
                        .principal(new JwtAuthenticationToken(jwt))
                        .with(httpRequest -> { httpRequest.setMethod("POST"); return httpRequest; })
                        .accept(MediaType.APPLICATION_JSON))
                .andExpectAll(status().isCreated(), content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON),
                        jsonPath("$.id").value(createdSportsCenterId.toString()),
                        jsonPath("$.city.id").value(moscowId().toString()), jsonPath("$.city.name").value("Москва"),
                        jsonPath("$.approved").doesNotExist(), jsonPath("$.ownerId").doesNotExist());

        ArgumentCaptor<CreateSportsCenterRequest> requestCaptor =
                ArgumentCaptor.forClass(CreateSportsCenterRequest.class);
        ArgumentCaptor<MultiValueMap<String, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(MultiValueMap.class);
        verify(jwtIdExtractor).extractUserId(jwt);
        verify(sportsCenterService).create(requestCaptor.capture(), filesCaptor.capture(), eq(ownerId));
        assertEquals(request, requestCaptor.getValue());

        MultiValueMap<String, MultipartFile> capturedFiles = filesCaptor.getValue();
        assertEquals(Set.of(temporaryPhotoId1.toString(), temporaryPhotoId2.toString()), capturedFiles.keySet());
        assertMultipartFile(photoFileName1, MediaType.IMAGE_JPEG_VALUE, photoBytes1,
                capturedFiles.getFirst(temporaryPhotoId1.toString()));
        assertMultipartFile(photoFileName2, MediaType.IMAGE_PNG_VALUE, photoBytes2,
                capturedFiles.getFirst(temporaryPhotoId2.toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"cityId\":null,", "\"cityId\":\"invalid\","})
    public void shouldReturnBadRequestWhenCreatingCenterWithMissingOrInvalidCityId(String cityField) throws Exception {
        String metadata = """
                {"name":"Center",%s"address":"Lenina 1","weekSchedule":[],"phone":"+79001234567","courts":[]}
                """.formatted(cityField);
        MockPart metadataPart = new MockPart("metadata", metadata.getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        mockMvc.perform(multipart("/sports-centers").part(metadataPart).principal(headAdminAuthentication()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldReturnBadRequestWhenCreatingCenterWithUnknownCity() throws Exception {
        UUID unknownCityId = UUID.randomUUID();
        CreateSportsCenterRequest request = new CreateSportsCenterRequest(
                "Center", unknownCityId, "Lenina 1", List.of(), "+79001234567", List.of());
        MockPart metadataPart = new MockPart("metadata", objectMapper.writeValueAsBytes(request));
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        CityNotFoundException exception = new CityNotFoundException(unknownCityId);
        when(sportsCenterService.create(eq(request), any(), eq(5L))).thenThrow(exception);

        mockMvc.perform(multipart("/sports-centers").part(metadataPart).principal(headAdminAuthentication()))
                .andExpectAll(status().isBadRequest(),
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                        jsonPath("$.title").value("City not found"),
                        jsonPath("$.detail").value(exception.getMessage()));

        verify(sportsCenterService).create(eq(request), any(), eq(5L));
    }

    @Test
    public void shouldRejectApprovalFieldWhenCreatingSportsCenter() throws Exception {
        String metadata = """
                {"name":"Center","cityId":"%s","address":"Lenina 1","weekSchedule":[],
                 "phone":"+79001234567","courts":[],"approved":true}
                """.formatted(moscowId());
        MockPart metadataPart = new MockPart("metadata", metadata.getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        mockMvc.perform(multipart("/sports-centers").part(metadataPart))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectUnknownNestedFieldWhenCreatingSportsCenter() throws Exception {
        String metadata = """
                {"name":"Center","cityId":"%s","address":"Lenina 1",
                 "weekSchedule":[{"dayOfWeek":"MONDAY","dayType":"DAY_OFF","ranges":[],"unexpected":1}],
                 "phone":"+79001234567","courts":[]}
                """.formatted(moscowId());
        MockPart metadataPart = new MockPart("metadata", metadata.getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        mockMvc.perform(multipart("/sports-centers").part(metadataPart))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldReturnSportsCenterWhenIdExists() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        SportsCenter expectedSportsCenter = mock(SportsCenter.class);

        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.of(expectedSportsCenter));
        when(expectedSportsCenter.id()).thenReturn(sportsCenterId);
        when(expectedSportsCenter.city()).thenReturn(moscow());

        mockMvc.perform(get("/sports-centers/{id}", sportsCenterId)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpectAll(status().isOk(), content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON),
                        jsonPath("$.id").value(sportsCenterId.toString()),
                        jsonPath("$.city.id").value(moscowId().toString()), jsonPath("$.city.name").value("Москва"),
                        jsonPath("$.approved").doesNotExist(), jsonPath("$.ownerId").doesNotExist());
        verify(sportsCenterService).get(sportsCenterId);
    }

    @Test
    public void shouldReturnNotFoundWhenSportsCenterIdDoesNotExist() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        when(sportsCenterService.get(sportsCenterId)).thenReturn(Optional.empty());

        mockMvc.perform(get("/sports-centers/{id}", sportsCenterId))
                .andExpectAll(status().isNotFound(), content().string(""));

        verify(sportsCenterService).get(sportsCenterId);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldPatchSportsCenterWhenValidData() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        String updatedName = "Updated Center";
        String entityTag = "\"5\"";
        Long expectedVersion = 5L;
        MockPart metadataPart = new MockPart("metadata", ("{\"name\":\"" + updatedName + "\"}").getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        SportsCenter updatedSportsCenter = mock(SportsCenter.class);
        when(updatedSportsCenter.id()).thenReturn(sportsCenterId);
        when(updatedSportsCenter.city()).thenReturn(moscow());
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);
        when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(expectedVersion), eq(5L)))
                .thenReturn(updatedSportsCenter);

        mockMvc.perform(multipart("/sports-centers/{id}", sportsCenterId)
                        .part(metadataPart)
                        .principal(headAdminAuthentication())
                        .with(httpRequest -> { httpRequest.setMethod("PATCH"); return httpRequest; })
                        .header(HttpHeaders.IF_MATCH, entityTag)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpectAll(status().isOk(), content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON),
                        jsonPath("$.id").value(sportsCenterId.toString()),
                        jsonPath("$.city.id").value(moscowId().toString()), jsonPath("$.city.name").value("Москва"),
                        jsonPath("$.approved").doesNotExist(), jsonPath("$.ownerId").doesNotExist());

        ArgumentCaptor<PatchSportsCenterRequest> requestCaptor = ArgumentCaptor.forClass(PatchSportsCenterRequest.class);
        ArgumentCaptor<MultiValueMap<String, MultipartFile>> filesCaptor = ArgumentCaptor.forClass(MultiValueMap.class);
        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(sportsCenterService).patch(eq(sportsCenterId), requestCaptor.capture(), filesCaptor.capture(),
                eq(expectedVersion), eq(5L));
        assertTrue(requestCaptor.getValue().getName().isPresent());
        assertEquals(updatedName, requestCaptor.getValue().getName().getValue());
        assertFalse(requestCaptor.getValue().getCityId().isPresent());
        assertTrue(filesCaptor.getValue().isEmpty());
    }

    @Test
    public void shouldPassCityIdToServiceWhenPatchingSportsCenter() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        String entityTag = "\"5\"";
        String metadata = "{\"cityId\":\"" + moscowId() + "\"}";
        MockPart metadataPart = new MockPart("metadata", metadata.getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        SportsCenter updatedSportsCenter = mock(SportsCenter.class);
        when(updatedSportsCenter.id()).thenReturn(sportsCenterId);
        when(updatedSportsCenter.city()).thenReturn(moscow());
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(5L);
        when(sportsCenterService.patch(eq(sportsCenterId), any(), any(), eq(5L), eq(5L)))
                .thenReturn(updatedSportsCenter);

        mockMvc.perform(multipart("/sports-centers/{id}", sportsCenterId)
                        .part(metadataPart)
                        .principal(headAdminAuthentication())
                        .with(httpRequest -> { httpRequest.setMethod("PATCH"); return httpRequest; })
                        .header(HttpHeaders.IF_MATCH, entityTag))
                .andExpectAll(status().isOk(), jsonPath("$.city.id").value(moscowId().toString()),
                        jsonPath("$.city.name").value("Москва"));

        ArgumentCaptor<PatchSportsCenterRequest> requestCaptor =
                ArgumentCaptor.forClass(PatchSportsCenterRequest.class);
        verify(sportsCenterService).patch(eq(sportsCenterId), requestCaptor.capture(), any(), eq(5L), eq(5L));
        assertTrue(requestCaptor.getValue().getCityId().isPresent());
        assertEquals(moscowId(), requestCaptor.getValue().getCityId().getValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"invalid\""})
    public void shouldReturnBadRequestWhenPatchingCenterWithInvalidCityId(String cityValue) throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        String metadata = "{\"cityId\":" + cityValue + "}";
        MockPart metadataPart = new MockPart("metadata", metadata.getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        mockMvc.perform(multipart("/sports-centers/{id}", sportsCenterId)
                        .part(metadataPart)
                        .principal(headAdminAuthentication())
                        .with(httpRequest -> { httpRequest.setMethod("PATCH"); return httpRequest; })
                        .header(HttpHeaders.IF_MATCH, "\"5\""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldRejectUnknownFieldWhenPatchingSportsCenter() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        MockPart metadataPart = new MockPart("metadata", "{\"name\":\"Updated Center\",\"approved\":true}".getBytes());
        metadataPart.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        mockMvc.perform(multipart("/sports-centers/{id}", sportsCenterId)
                        .part(metadataPart)
                        .with(httpRequest -> { httpRequest.setMethod("PATCH"); return httpRequest; })
                        .header(HttpHeaders.IF_MATCH, "\"5\""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sportsCenterService);
    }

    @Test
    public void shouldDeleteSportsCenterWhenIdExistWithStatusNoContent() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        String entityTag = "\"5\"";
        Long expectedVersion = 5L;
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);

        mockMvc.perform(delete("/sports-centers/{id}", sportsCenterId)
                        .principal(headAdminAuthentication())
                        .header(HttpHeaders.IF_MATCH, entityTag))
                .andExpectAll(status().isNoContent(), content().string(""));
        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(sportsCenterService).delete(sportsCenterId, expectedVersion, 5L);
    }

    @Test
    public void shouldPassMissingEntityTagToServiceWhenDeletingSportsCenter() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        when(versionEntityTagCodec.parseVersion(null)).thenReturn(null);

        mockMvc.perform(delete("/sports-centers/{id}", sportsCenterId).principal(headAdminAuthentication()))
                .andExpectAll(status().isNoContent(), content().string(""));

        verify(versionEntityTagCodec).parseVersion(null);
        verify(sportsCenterService).delete(sportsCenterId, null, 5L);
    }

    @Test
    public void shouldReturnAdminsResponseWhenValidRequest() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        int page = 1, size = 3, expectedAdminCount = 2;
        long totalElements = 5L;
        Long version = 1L, requestingUserId = 5L, anyaId = 1L, borisId = 2L;
        String anyaName = "Anya1", borisName = "Boris";
        List<AppUserResponse> admins = List.of(
                new AppUserResponse(anyaId, anyaName, Set.of(UserRole.USER, UserRole.CENTER_ADMIN)),
                new AppUserResponse(borisId, borisName,
                        Set.of(UserRole.USER, UserRole.CENTER_ADMIN, UserRole.CENTER_CREATOR)));
        Page<AppUserResponse> adminsPage = new PageImpl<>(admins, PageRequest.of(page, size), totalElements);
        SportsCenterAdminsResponse response = new SportsCenterAdminsResponse(version, adminsPage);
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(sportsCenterService.getAdmins(sportsCenterId, page, size, requestingUserId)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", sportsCenterId)
                        .param("page", Integer.toString(page)).param("size", Integer.toString(size))
                        .principal(authentication)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.version").value(version))
                .andExpect(jsonPath("$.admins.content.length()").value(expectedAdminCount));

        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).getAdmins(sportsCenterId, page, size, requestingUserId);
        verifyNoInteractions(versionEntityTagCodec);
    }

    @Test
    public void shouldUseDefaultPageParametersWhenGettingAdmins() throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        int expectedPage = 0, expectedSize = 20;
        Long version = 1L, requestingUserId = 5L;
        Page<AppUserResponse> adminsPage = Page.empty(PageRequest.of(expectedPage, expectedSize));
        SportsCenterAdminsResponse response = new SportsCenterAdminsResponse(version, adminsPage);
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(sportsCenterService.getAdmins(sportsCenterId, expectedPage, expectedSize, requestingUserId))
                .thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", sportsCenterId)
                        .principal(authentication)))
                .andExpect(status().isOk());

        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).getAdmins(sportsCenterId, expectedPage, expectedSize, requestingUserId);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    public void shouldAcceptBoundaryPageSizesWhenGettingAdmins(int size) throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        int page = 0;
        Long version = 1L, requestingUserId = 5L;
        SportsCenterAdminsResponse response =
                new SportsCenterAdminsResponse(version, Page.empty(PageRequest.of(page, size)));
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(sportsCenterService.getAdmins(sportsCenterId, page, size, requestingUserId)).thenReturn(response);

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", sportsCenterId)
                        .param("page", Integer.toString(page)).param("size", Integer.toString(size))
                        .principal(authentication)))
                .andExpect(status().isOk());

        verify(sportsCenterService).getAdmins(sportsCenterId, page, size, requestingUserId);
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "0, 101", "abc, 20", "0, abc"})
    public void shouldReturnBadRequestWhenAdminsPageParametersAreInvalid(String page, String size) throws Exception {
        UUID sportsCenterId = UUID.randomUUID();
        JwtAuthenticationToken authentication = headAdminAuthentication();

        assertDoesNotThrow(() -> mockMvc.perform(get("/sports-centers/{id}/admins", sportsCenterId)
                        .param("page", page).param("size", size).principal(authentication)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(jwtIdExtractor, sportsCenterService, versionEntityTagCodec);
    }

    @Test
    public void shouldReturnNoContentWhenAdminIsRemoved() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long targetUserId = 10L, requestingUserId = 5L, expectedVersion = 3L;
        String entityTag = "\"3\"";
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(entityTag)).thenReturn(expectedVersion);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetUserId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpectAll(status().isNoContent(), content().string(""));

        verify(versionEntityTagCodec).parseVersion(entityTag);
        verify(jwtIdExtractor).extractUserId(authentication.getToken());
        verify(sportsCenterService).removeAdmin(centerId, targetUserId, expectedVersion, requestingUserId);
    }

    @Test
    public void shouldReturnBadRequestWhenRemovalCenterIdIsInvalid() throws Exception {
        String centerId = "not-a-uuid", entityTag = "\"3\"";
        Long targetUserId = 10L;
        JwtAuthenticationToken authentication = headAdminAuthentication();

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetUserId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(versionEntityTagCodec, jwtIdExtractor, sportsCenterService);
    }

    @Test
    public void shouldReturnBadRequestWhenRemovalTargetUserIdIsInvalid() throws Exception {
        UUID centerId = UUID.randomUUID();
        String targetUserId = "abc", entityTag = "\"3\"";
        JwtAuthenticationToken authentication = headAdminAuthentication();

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetUserId)
                        .header(HttpHeaders.IF_MATCH, entityTag).principal(authentication)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(versionEntityTagCodec, jwtIdExtractor, sportsCenterService);
    }

    @Test
    public void shouldPassMissingEntityTagToServiceWhenRemovingAdmin() throws Exception {
        UUID centerId = UUID.randomUUID();
        Long targetUserId = 10L, requestingUserId = 5L;
        JwtAuthenticationToken authentication = headAdminAuthentication();
        when(versionEntityTagCodec.parseVersion(null)).thenReturn(null);

        assertDoesNotThrow(() -> mockMvc.perform(delete("/sports-centers/{id}/admins/{userId}", centerId, targetUserId)
                        .principal(authentication)));

        verify(versionEntityTagCodec).parseVersion(null);
        verify(sportsCenterService).removeAdmin(centerId, targetUserId, null, requestingUserId);
    }

    private JwtAuthenticationToken headAdminAuthentication() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("5").build();
        when(jwtIdExtractor.extractUserId(jwt)).thenReturn(5L);
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_HEAD_ADMIN")));
    }

    private void assertMultipartFile(String expectedFileName, String expectedContentType, byte[] expectedBytes,
            MultipartFile actualFile)
            throws Exception {
        assertEquals(expectedFileName, actualFile.getOriginalFilename());
        assertEquals(expectedContentType, actualFile.getContentType());
        assertArrayEquals(expectedBytes, actualFile.getBytes());
    }
}
