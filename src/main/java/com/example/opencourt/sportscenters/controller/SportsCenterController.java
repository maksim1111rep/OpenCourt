package com.example.opencourt.sportscenters.controller;

import com.example.opencourt.auth.service.JwtIdExtractor;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.response.SportsCenterResponse;
import com.example.opencourt.sportscenters.controller.request.create.CreateSportsCenterRequest;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.service.SportsCenterService;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.model.SportsCenter;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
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
        checkPatchAccess(id, authentication);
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
        try {
            checkOwnership(id, authentication);
        } catch (SportsCenterNotFoundException exception) {
            return;
        }
        Long expectedVersion = versionEntityTagCodec.parseVersion(ifMatch);
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        sportsCenterService.delete(id, expectedVersion, userId);
    }

    private void checkPatchAccess(UUID sportsCenterId, JwtAuthenticationToken authentication) {
        boolean isHeadAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_HEAD_ADMIN"));
        if (isHeadAdmin) {
            return;
        }
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        Long ownerId = sportsCenterService.getOwnerId(sportsCenterId);
        if (userId.equals(ownerId)) {
            return;
        }
        boolean isCenterAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_CENTER_ADMIN"));
        if (!isCenterAdmin || !sportsCenterService.isAdmin(sportsCenterId, userId)) {
            throw new AccessDeniedException("User is not an owner or an assigned administrator of the sports center");
        }
    }

    private void checkOwnership(UUID sportsCenterId, JwtAuthenticationToken authentication) {
        boolean isHeadAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_HEAD_ADMIN"));
        if (isHeadAdmin) {
            return;
        }
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        Long ownerId = sportsCenterService.getOwnerId(sportsCenterId);
        if (!userId.equals(ownerId)) {
            throw new AccessDeniedException("Sports center does not belong to the current user");
        }
    }
}
