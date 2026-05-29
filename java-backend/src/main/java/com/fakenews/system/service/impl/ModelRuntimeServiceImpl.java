package com.fakenews.system.service.impl;

import com.fakenews.system.dto.VersionResponse;
import com.fakenews.system.error.ModelGatewayException;
import com.fakenews.system.service.ModelRuntimeService;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@Service
public class ModelRuntimeServiceImpl implements ModelRuntimeService {

    private final RestClient restClient;

    public ModelRuntimeServiceImpl(RestClient modelRestClient) {
        this.restClient = modelRestClient;
    }

    public VersionResponse version() {
        return get("/api/model/version", VersionResponse.class);
    }

    public VersionResponse version(String artifactPath) {
        if (artifactPath == null || artifactPath.isBlank()) {
            return version();
        }
        return get("/api/model/version?artifact_path=" + UriUtils.encode(artifactPath, java.nio.charset.StandardCharsets.UTF_8), VersionResponse.class);
    }

    public VersionResponse switchArtifact(String artifactPath) {
        return post("/api/model/admin/switch", Map.of("artifact_path", artifactPath), VersionResponse.class);
    }

    private <T> T get(String path, Class<T> responseType) {
        try {
            return restClient.get()
                    .uri(path)
                    .retrieve()
                    .body(responseType);
        } catch (RestClientResponseException ex) {
            throw ModelGatewayException.fromModelService(ex);
        } catch (ResourceAccessException ex) {
            throw ModelGatewayException.timeout(ex);
        }
    }

    private <T> T post(String path, Object requestBody, Class<T> responseType) {
        try {
            return restClient.post()
                    .uri(path)
                    .body(requestBody)
                    .retrieve()
                    .body(responseType);
        } catch (RestClientResponseException ex) {
            throw ModelGatewayException.fromModelService(ex);
        } catch (ResourceAccessException ex) {
            throw ModelGatewayException.timeout(ex);
        }
    }
}
