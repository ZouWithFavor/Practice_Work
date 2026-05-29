package com.fakenews.system.controller.detection;

import com.fakenews.system.dto.BatchPredictionRequest;
import com.fakenews.system.dto.BatchPredictionResponse;
import com.fakenews.system.dto.PredictionRequest;
import com.fakenews.system.dto.PredictionResponse;
import com.fakenews.system.service.ModelGatewayService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class DetectionController {

    private final ModelGatewayService modelGatewayService;

    public DetectionController(ModelGatewayService modelGatewayService) {
        this.modelGatewayService = modelGatewayService;
    }

    @PostMapping(value = "/predict", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public PredictionResponse predict(@Valid @RequestBody PredictionRequest requestBody) {
        return modelGatewayService.predict(requestBody);
    }

    @PostMapping(value = "/explain", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public PredictionResponse explain(@Valid @RequestBody PredictionRequest requestBody) {
        return modelGatewayService.explain(requestBody);
    }

    @PostMapping(value = "/predict/batch", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public BatchPredictionResponse predictBatch(@Valid @RequestBody BatchPredictionRequest requestBody) {
        return modelGatewayService.predictBatch(requestBody);
    }
}
