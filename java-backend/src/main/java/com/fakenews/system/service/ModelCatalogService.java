package com.fakenews.system.service;

import com.fakenews.system.entity.ModelVersionEntity;

import java.util.List;

public interface ModelCatalogService {

    List<ModelVersionEntity> listModelVersions();

    ModelVersionEntity switchModel(Long modelVersionId, Long operatorUserId, String switchReason);

    void deleteModel(Long modelVersionId, Long operatorUserId);

    ModelVersionEntity syncCurrentRuntimeModel();
}
