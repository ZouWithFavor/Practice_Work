package com.fakenews.system.service;

import com.fakenews.system.dto.AdminTrainingJobRequest;
import com.fakenews.system.entity.TrainingJobEntity;
import com.fakenews.system.support.CurrentUserHolder;

public interface AdminTrainingService {

    TrainingJobEntity startTraining(CurrentUserHolder.CurrentUser currentUser, AdminTrainingJobRequest request);
}
