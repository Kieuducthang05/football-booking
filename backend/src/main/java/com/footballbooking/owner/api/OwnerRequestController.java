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

import com.footballbooking.owner.application.OwnerRequestService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner-requests")
public class OwnerRequestController {

	private final OwnerRequestService ownerRequestService;

	public OwnerRequestController(OwnerRequestService ownerRequestService) {
		this.ownerRequestService = ownerRequestService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<OwnerRequestResponse> create(
			@Valid @RequestBody CreateOwnerRequestRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ownerRequestService.create(request));
	}

	@GetMapping("/me")
	public OwnerRequestResponse getMine() {
		return ownerRequestService.getMine();
	}

	@PatchMapping("/me/cancel")
	public OwnerRequestResponse cancelMine() {
		return ownerRequestService.cancelMine();
	}
}
