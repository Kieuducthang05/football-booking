package com.footballbooking.safety.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.safety.application.ContentReportService;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/content-reports")
public class ContentReportController {

	private final ContentReportService contentReportService;
	private final ActivityRateLimitService rateLimitService;

	public ContentReportController(
			ContentReportService contentReportService,
			ActivityRateLimitService rateLimitService) {
		this.contentReportService = contentReportService;
		this.rateLimitService = rateLimitService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ContentReportResponse create(@Valid @RequestBody CreateContentReportRequest request) {
		rateLimitService.check(ActivityRateLimitAction.REPORT);
		return contentReportService.create(request);
	}
}
