package com.example.opencourt.user.controller;

import com.example.opencourt.user.controller.request.AddUserRoleRequest;
import com.example.opencourt.user.service.UserRoleService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/users")
public class AdminUserController {

    private final UserRoleService userRoleService;

    public AdminUserController(UserRoleService userRoleService) {
        this.userRoleService = userRoleService;
    }

    @PostMapping("/{userId}/add-role")
    public ResponseEntity<Void> addRole(@PathVariable Long userId, @Valid @RequestBody AddUserRoleRequest request) {
        userRoleService.addRole(userId, request.role());
        return ResponseEntity.noContent().build();
    }
}
