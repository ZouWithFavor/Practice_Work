package com.fakenews.system.service;

import com.fakenews.system.dto.VersionResponse;

public interface ModelRuntimeService {

    VersionResponse version();

    VersionResponse version(String artifactPath);

    VersionResponse switchArtifact(String artifactPath);
}
