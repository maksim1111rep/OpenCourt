package com.example.opencourt.user.controller;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.service.AdminSportsCenterService;
import com.example.opencourt.user.controller.request.AddUserRoleRequest;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class AdminUserController {

    private final UserRoleService userRoleService;
    private final AdminSportsCenterService adminSportsCenterService;

    public AdminUserController(UserRoleService userRoleService, AdminSportsCenterService adminSportsCenterService) {
        this.userRoleService = userRoleService;
        this.adminSportsCenterService = adminSportsCenterService;
    }

    @PostMapping("/users/{userId}/add-role")
    public ResponseEntity<Void> addRole(@PathVariable Long userId, @Valid @RequestBody AddUserRoleRequest request) {
        userRoleService.addRole(userId, request.role());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/users/{userId}/roles/{role}")
    public ResponseEntity<Void> removeRole(@PathVariable Long userId, @PathVariable UserRole role) {
        userRoleService.removeRole(userId, role);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sports-centers/pending")
    public ResponseEntity<Page<PendingSportsCenterResponse>> getPendingSportsCenters(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page number must be at least 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "Page size must be at least 1")
            @Max(value = 100, message = "Page size must not exceed 100") int size) {
        return new ResponseEntity<>(adminSportsCenterService.getPendingCenters(page, size), HttpStatus.OK);
    }
}
