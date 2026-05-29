package com.fakenews.system.controller;

import com.fakenews.system.dto.ManualReviewApplyRequest;
import com.fakenews.system.dto.ManualReviewRequestResponse;
import com.fakenews.system.service.ManualReviewService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reviews")
public class ManualReviewController {

    private final ManualReviewService manualReviewService;

    public ManualReviewController(ManualReviewService manualReviewService) {
        this.manualReviewService = manualReviewService;
    }

    @GetMapping(value = "/requests", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<ManualReviewRequestResponse> listMyRequests(
            @RequestParam(name = "event_id", required = false) String eventCode
    ) {
        return manualReviewService.listMyReviewRequests(eventCode);
    }

    @PostMapping(value = "/requests", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ManualReviewRequestResponse createRequest(@Valid @RequestBody ManualReviewApplyRequest request) {
        return manualReviewService.createReviewRequest(request);
    }
}
