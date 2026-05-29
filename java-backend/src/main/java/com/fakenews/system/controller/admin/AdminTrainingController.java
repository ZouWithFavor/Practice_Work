package com.fakenews.system.controller.admin;

import com.fakenews.system.dto.AdminTrainingJobRequest;
import com.fakenews.system.dto.AdminTrainingJobLogResponse;
import com.fakenews.system.dto.AdminTrainingJobResponse;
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
@RequestMapping("/api/admin/training-jobs")
public class AdminTrainingController {

    private final AdminService adminService;

    public AdminTrainingController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<AdminTrainingJobResponse> listTrainingJobs() {
        return adminService.listTrainingJobs();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public AdminTrainingJobResponse startTraining(@Valid @RequestBody AdminTrainingJobRequest request) {
        return adminService.startTraining(request);
    }

    @GetMapping(value = "/{jobId}/log", produces = MediaType.APPLICATION_JSON_VALUE)
    public AdminTrainingJobLogResponse getTrainingJobLog(
            @PathVariable Long jobId,
            @RequestParam(name = "lines", required = false) Integer lines
    ) {
        return adminService.getTrainingJobLog(jobId, lines);
    }
}
