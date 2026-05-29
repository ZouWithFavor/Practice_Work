package com.fakenews.system.controller.admin;

import com.fakenews.system.dto.AdminUserRoleUpdateRequest;
import com.fakenews.system.dto.AdminUserStatusUpdateRequest;
import com.fakenews.system.dto.AdminUserSummaryResponse;
import com.fakenews.system.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminService adminService;

    public AdminUserController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<AdminUserSummaryResponse> listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status
    ) {
        return adminService.listUsers(keyword, status);
    }

    @PostMapping(value = "/{userId}/status", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public AdminUserSummaryResponse updateUserStatus(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserStatusUpdateRequest request
    ) {
        return adminService.updateUserStatus(userId, request);
    }

    @PostMapping(value = "/{userId}/roles", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public AdminUserSummaryResponse updateUserRoles(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserRoleUpdateRequest request
    ) {
        return adminService.updateUserRoles(userId, request);
    }
}
