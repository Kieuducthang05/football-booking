package com.footballbooking.pricing.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.pricing.application.OperatingHoursService;

@RestController
@RequestMapping("/api/stadiums")
public class PublicOperatingHoursController {

	private final OperatingHoursService operatingHoursService;

	public PublicOperatingHoursController(OperatingHoursService operatingHoursService) {
		this.operatingHoursService = operatingHoursService;
	}

	@GetMapping("/{id}/operating-hours")
	public List<OperatingHoursResponse> get(@PathVariable Long id) {
		return operatingHoursService.getPublic(id);
	}
}
