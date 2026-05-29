package com.fakenews.system.service;

import com.fakenews.system.dto.BatchPredictionRequest;
import com.fakenews.system.dto.BatchPredictionResponse;
import com.fakenews.system.dto.DatasetExampleDetailResponse;
import com.fakenews.system.dto.DatasetExampleListResponse;
import com.fakenews.system.dto.HealthResponse;
import com.fakenews.system.dto.PredictionRequest;
import com.fakenews.system.dto.PredictionResponse;
import com.fakenews.system.dto.VersionResponse;

public interface ModelGatewayService {

    HealthResponse health();

    VersionResponse version();

    DatasetExampleListResponse listTestExamples(String language);

    DatasetExampleDetailResponse getTestExample(int index, String language);

    PredictionResponse predict(PredictionRequest requestBody);

    PredictionResponse explain(PredictionRequest requestBody);

    BatchPredictionResponse predictBatch(BatchPredictionRequest requestBody);
}
