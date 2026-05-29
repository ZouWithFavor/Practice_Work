package com.fakenews.system.controller.admin;

import com.fakenews.system.dto.AdminModelVersionResponse;
import com.fakenews.system.dto.AdminSwitchModelRequest;
import com.fakenews.system.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/models")
public class AdminModelController {

    private final AdminService adminService;

    public AdminModelController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<AdminModelVersionResponse> listModels() {
        return adminService.listModels();
    }

    @PostMapping(value = "/switch", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public AdminModelVersionResponse switchModel(@Valid @RequestBody AdminSwitchModelRequest request) {
        return adminService.switchModel(request);
    }

    @DeleteMapping("/{modelVersionId}")
    public void deleteModel(@PathVariable Long modelVersionId) {
        adminService.deleteModel(modelVersionId);
    }
}
