package com.footballbooking.safety.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.api.PageResponse;
import com.footballbooking.safety.application.AdminContentReportService;
import com.footballbooking.safety.domain.ContentReportStatus;
import com.footballbooking.chat.api.AdminChatReportContextResponse;
import com.footballbooking.chat.application.AdminChatReportContextService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/content-reports")
public class AdminContentReportController {

	private final AdminContentReportService adminContentReportService;
	private final AdminChatReportContextService chatReportContextService;

	public AdminContentReportController(
			AdminContentReportService adminContentReportService,
			AdminChatReportContextService chatReportContextService) {
		this.adminContentReportService = adminContentReportService;
		this.chatReportContextService = chatReportContextService;
	}

	@GetMapping
	public PageResponse<ContentReportResponse> list(
			@RequestParam(required = false) ContentReportStatus status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return adminContentReportService.list(status, page, size);
	}

	@GetMapping("/{id}")
	public ContentReportResponse detail(@PathVariable Long id) {
		return adminContentReportService.detail(id);
	}

	@GetMapping("/{id}/message-context")
	public AdminChatReportContextResponse messageContext(
			@PathVariable Long id,
			@RequestParam String auditReason) {
		return chatReportContextService.context(id, auditReason);
	}

	@PatchMapping("/{id}/resolve")
	public ContentReportResponse resolve(
			@PathVariable Long id,
			@Valid @RequestBody ResolveContentReportRequest request) {
		return adminContentReportService.resolve(id, request);
	}
}
