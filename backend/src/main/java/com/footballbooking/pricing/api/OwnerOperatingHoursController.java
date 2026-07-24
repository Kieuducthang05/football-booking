package com.footballbooking.pricing.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.pricing.application.OperatingHoursService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner/stadiums")
public class OwnerOperatingHoursController {

	private final OperatingHoursService operatingHoursService;

	public OwnerOperatingHoursController(OperatingHoursService operatingHoursService) {
		this.operatingHoursService = operatingHoursService;
	}

	@GetMapping("/{id}/operating-hours")
	public List<OperatingHoursResponse> get(@PathVariable Long id) {
		return operatingHoursService.getOwner(id);
	}

	@PutMapping("/{id}/operating-hours")
	public List<OperatingHoursResponse> replace(
			@PathVariable Long id,
			@Valid @RequestBody UpdateOperatingHoursRequest request) {
		return operatingHoursService.replace(id, request);
	}
}
