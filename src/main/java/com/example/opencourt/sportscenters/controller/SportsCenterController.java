package com.example.opencourt.sportscenters.controller;

import com.example.opencourt.auth.service.JwtIdExtractor;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.request.AssignSportsCenterAdminRequest;
import com.example.opencourt.sportscenters.controller.response.SportsCenterAdminsResponse;
import com.example.opencourt.sportscenters.controller.response.SportsCenterResponse;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.model.SportsCenter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping(value = "/sports-centers", produces = "application/json")
public class SportsCenterController {

    private final SportsCenterService sportsCenterService;
    private final VersionEntityTagCodec versionEntityTagCodec;
    private final JwtIdExtractor jwtIdExtractor;

    @Autowired
    public SportsCenterController(SportsCenterService sportsCenterService,
                                  VersionEntityTagCodec versionEntityTagCodec, JwtIdExtractor jwtIdExtractor) {
        this.sportsCenterService = sportsCenterService;
        this.versionEntityTagCodec = versionEntityTagCodec;
        this.jwtIdExtractor = jwtIdExtractor;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SportsCenterResponse> createSportsCenter(
            @Valid @RequestPart("metadata") CreateSportsCenterRequest request,
            @RequestParam MultiValueMap<String, MultipartFile> files,
            JwtAuthenticationToken authentication) throws IOException {
        Long ownerId = jwtIdExtractor.extractUserId(authentication.getToken());
        SportsCenter sportsCenter = sportsCenterService.create(request, files, ownerId);
        return new ResponseEntity<>(new SportsCenterResponse(sportsCenter), HttpStatus.CREATED);
    }

    @PostMapping("/{centerId}/assign-admin")
    public ResponseEntity<Void> assignAdmin(@PathVariable UUID centerId,
            @Valid @RequestBody AssignSportsCenterAdminRequest request,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            JwtAuthenticationToken authentication) {
        Long expectedVersion = versionEntityTagCodec.parseVersion(ifMatch);
        Long requestingUserId = jwtIdExtractor.extractUserId(authentication.getToken());
        sportsCenterService.assignAdmin(centerId, request.userId(), expectedVersion, requestingUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    public ResponseEntity<SportsCenterResponse> getSportsCenter(@PathVariable UUID id) {
        Optional<SportsCenter> optionalSportsCenter = sportsCenterService.get(id);
        if (optionalSportsCenter.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return new ResponseEntity<>(new SportsCenterResponse(optionalSportsCenter.get()), HttpStatus.OK);
    }

    @PatchMapping("/{id}")
    public ResponseEntity<SportsCenterResponse> patchSportsCenter(@PathVariable UUID id,
            @Valid @RequestPart("metadata") PatchSportsCenterRequest request,
            @RequestParam MultiValueMap<String, MultipartFile> files,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            JwtAuthenticationToken authentication) throws IOException {
        Long expectedVersion = versionEntityTagCodec.parseVersion(ifMatch);
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        SportsCenter sportsCenter = sportsCenterService.patch(id, request, files, expectedVersion, userId);
        return new ResponseEntity<>(new SportsCenterResponse(sportsCenter), HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSportsCenter(@PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            JwtAuthenticationToken authentication) {
        Long expectedVersion = versionEntityTagCodec.parseVersion(ifMatch);
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        sportsCenterService.delete(id, expectedVersion, userId);
    }

    @GetMapping("/{id}/admins")
    public ResponseEntity<SportsCenterAdminsResponse> getSportsCenterAdmins(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page number must be at least 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "Page size must be at least 1")
            @Max(value = 100, message = "Page size must not exceed 100") int size,
            JwtAuthenticationToken authentication) {
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        SportsCenterAdminsResponse response = sportsCenterService.getAdmins(id, page, size, userId);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @DeleteMapping("/{sportsCenterId}/admins/{targetUserId}")
    public ResponseEntity<Void> removeSportsCentersAdmin(
            @PathVariable UUID sportsCenterId, @PathVariable Long targetUserId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            JwtAuthenticationToken authentication
    ) {
        Long requestingUserId = jwtIdExtractor.extractUserId(authentication.getToken());
        Long expectedVersion = versionEntityTagCodec.parseVersion(ifMatch);
        sportsCenterService.removeAdmin(sportsCenterId, targetUserId, expectedVersion, requestingUserId);
        return ResponseEntity.noContent().build();
    }
}
