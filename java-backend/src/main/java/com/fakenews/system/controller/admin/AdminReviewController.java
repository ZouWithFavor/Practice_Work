package com.fakenews.system.controller.admin;

import com.fakenews.system.dto.AdminManualReviewCompleteRequest;
import com.fakenews.system.dto.ManualReviewRequestResponse;
import com.fakenews.system.service.ManualReviewService;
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
@RequestMapping("/api/admin/reviews")
public class AdminReviewController {

    private final ManualReviewService manualReviewService;

    public AdminReviewController(ManualReviewService manualReviewService) {
        this.manualReviewService = manualReviewService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<ManualReviewRequestResponse> listReviewRequests(
            @RequestParam(required = false) String status,
            @RequestParam(name = "mine", defaultValue = "false") boolean mineOnly
    ) {
        return manualReviewService.listAdminReviewRequests(status, mineOnly);
    }

    @PostMapping(value = "/{reviewRequestId}/claim", produces = MediaType.APPLICATION_JSON_VALUE)
    public ManualReviewRequestResponse claimReviewRequest(@PathVariable Long reviewRequestId) {
        return manualReviewService.claimReviewRequest(reviewRequestId);
    }

    @PostMapping(value = "/{reviewRequestId}/complete", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ManualReviewRequestResponse completeReviewRequest(
            @PathVariable Long reviewRequestId,
            @Valid @RequestBody AdminManualReviewCompleteRequest request
    ) {
        return manualReviewService.completeReviewRequest(reviewRequestId, request);
    }
}
