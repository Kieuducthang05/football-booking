package com.footballbooking.owner.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.owner.application.StadiumApplicationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/stadium-applications")
public class StadiumApplicationController {

	private final StadiumApplicationService applicationService;

	public StadiumApplicationController(StadiumApplicationService applicationService) {
		this.applicationService = applicationService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<StadiumApplicationResponse> create(
			@Valid @RequestBody CreateStadiumApplicationRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(applicationService.create(request));
	}

	@GetMapping("/me")
	public StadiumApplicationResponse getMine() {
		return applicationService.getMine();
	}

	@PatchMapping("/me/cancel")
	public StadiumApplicationResponse cancelMine() {
		return applicationService.cancelMine();
	}
}
