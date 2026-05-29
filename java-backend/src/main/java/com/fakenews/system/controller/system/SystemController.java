package com.fakenews.system.controller.system;

import com.fakenews.system.dto.HealthResponse;
import com.fakenews.system.dto.VersionResponse;
import com.fakenews.system.service.ModelGatewayService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class SystemController {

    private final ModelGatewayService modelGatewayService;

    public SystemController(ModelGatewayService modelGatewayService) {
        this.modelGatewayService = modelGatewayService;
    }

    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    public HealthResponse health() {
        return modelGatewayService.health();
    }

    @GetMapping(value = "/version", produces = MediaType.APPLICATION_JSON_VALUE)
    public VersionResponse version() {
        return modelGatewayService.version();
    }
}
