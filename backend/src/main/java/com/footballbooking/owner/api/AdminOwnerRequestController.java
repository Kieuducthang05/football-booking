package com.footballbooking.owner.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.owner.application.OwnerRequestService;
import com.footballbooking.owner.domain.OwnerRequestStatus;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/owner-requests")
public class AdminOwnerRequestController {

	private final OwnerRequestService ownerRequestService;

	public AdminOwnerRequestController(OwnerRequestService ownerRequestService) {
		this.ownerRequestService = ownerRequestService;
	}

	@GetMapping
	public List<OwnerRequestResponse> list(
			@RequestParam(required = false) OwnerRequestStatus status) {
		return ownerRequestService.list(status);
	}

	@GetMapping("/{id}")
	public OwnerRequestResponse get(@PathVariable Long id) {
		return ownerRequestService.get(id);
	}

	@PatchMapping("/{id}/approve")
	public OwnerRequestResponse approve(@PathVariable Long id) {
		return ownerRequestService.approve(id);
	}

	@PatchMapping("/{id}/reject")
	public OwnerRequestResponse reject(
			@PathVariable Long id,
			@Valid @RequestBody RejectOwnerRequestRequest request) {
		return ownerRequestService.reject(id, request.rejectionReason());
	}
}
