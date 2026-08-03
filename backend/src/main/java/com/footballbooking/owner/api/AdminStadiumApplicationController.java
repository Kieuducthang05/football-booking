package com.footballbooking.owner.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.owner.application.StadiumApplicationService;
import com.footballbooking.owner.domain.StadiumApplicationStatus;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/stadium-applications")
public class AdminStadiumApplicationController {

	private final StadiumApplicationService applicationService;

	public AdminStadiumApplicationController(StadiumApplicationService applicationService) {
		this.applicationService = applicationService;
	}

	@GetMapping
	public List<StadiumApplicationResponse> list(
			@RequestParam(required = false) StadiumApplicationStatus status) {
		return applicationService.list(status);
	}

	@GetMapping("/{id}")
	public StadiumApplicationResponse get(@PathVariable Long id) {
		return applicationService.get(id);
	}

	@PatchMapping("/{id}/approve")
	public StadiumApplicationResponse approve(@PathVariable Long id) {
		return applicationService.approve(id);
	}

	@PatchMapping("/{id}/reject")
	public StadiumApplicationResponse reject(
			@PathVariable Long id,
			@Valid @RequestBody RejectStadiumApplicationRequest request) {
		return applicationService.reject(id, request.rejectionReason());
	}
}
