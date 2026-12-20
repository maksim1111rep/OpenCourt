package com.example.opencourt.sportscenters.controller;

import com.example.opencourt.auth.service.JwtIdExtractor;
import com.example.opencourt.sportscenters.controller.etag.VersionEntityTagCodec;
import com.example.opencourt.sportscenters.controller.response.AdminSportsCenterResponse;
import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/admin")
public class AdminSportsCenterController {

    private final AdminSportsCenterService adminSportsCenterService;
    private final VersionEntityTagCodec versionEntityTagCodec;
    private final JwtIdExtractor jwtIdExtractor;

    public AdminSportsCenterController(AdminSportsCenterService adminSportsCenterService,
                                       VersionEntityTagCodec versionEntityTagCodec, JwtIdExtractor jwtIdExtractor) {
        this.adminSportsCenterService = adminSportsCenterService;
        this.versionEntityTagCodec = versionEntityTagCodec;
        this.jwtIdExtractor = jwtIdExtractor;
    }

    @GetMapping("/sports-centers/pending")
    public ResponseEntity<Page<PendingSportsCenterResponse>> getPendingSportsCenters(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page number must be at least 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "Page size must be at least 1")
            @Max(value = 100, message = "Page size must not exceed 100") int size) {
        return new ResponseEntity<>(adminSportsCenterService.getPendingCenters(page, size), HttpStatus.OK);
    }

    @GetMapping("/sports-centers/{id}")
    public ResponseEntity<AdminSportsCenterResponse> getSportsCenter(@PathVariable UUID id) {
        return new ResponseEntity<>(adminSportsCenterService.get(id), HttpStatus.OK);
    }

    @PostMapping("/sports-centers/{id}/approve")
    public ResponseEntity<Void> approveSportsCenter(@PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            JwtAuthenticationToken authentication) {
        Long expectedVersion = versionEntityTagCodec.parseVersion(ifMatch);
        Long userId = jwtIdExtractor.extractUserId(authentication.getToken());
        adminSportsCenterService.approve(id, expectedVersion, userId);
        return ResponseEntity.noContent().build();
    }
}
