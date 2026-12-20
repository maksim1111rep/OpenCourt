package com.example.opencourt.user.controller;

import com.example.opencourt.user.controller.request.AddUserRoleRequest;
import com.example.opencourt.user.controller.response.AdminUserResponse;
import com.example.opencourt.user.model.UserRole;
import com.example.opencourt.user.service.AdminUserService;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class AdminUserController {

    private final UserRoleService userRoleService;
    private final AdminUserService adminUserService;

    public AdminUserController(UserRoleService userRoleService, AdminUserService adminUserService) {
        this.userRoleService = userRoleService;
        this.adminUserService = adminUserService;
    }

    @GetMapping("/users/{userId}")
    public ResponseEntity<AdminUserResponse> getUser(@PathVariable Long userId) {
        return new ResponseEntity<>(adminUserService.get(userId), HttpStatus.OK);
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
}
