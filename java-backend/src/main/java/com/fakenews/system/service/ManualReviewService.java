package com.fakenews.system.service;

import com.fakenews.system.dto.AdminManualReviewCompleteRequest;
import com.fakenews.system.dto.ManualReviewApplyRequest;
import com.fakenews.system.dto.ManualReviewRequestResponse;

import java.util.List;

public interface ManualReviewService {

    void createAutomaticReviewRequest(Long resultId, Long applicantUserId, String applyReason);

    ManualReviewRequestResponse createReviewRequest(ManualReviewApplyRequest request);

    List<ManualReviewRequestResponse> listMyReviewRequests(String eventCode);

    List<ManualReviewRequestResponse> listAdminReviewRequests(String status, boolean mineOnly);

    ManualReviewRequestResponse claimReviewRequest(Long reviewRequestId);

    ManualReviewRequestResponse completeReviewRequest(Long reviewRequestId, AdminManualReviewCompleteRequest request);
}
