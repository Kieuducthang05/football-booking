package com.footballbooking.booking.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.booking.application.FieldAvailabilityService;

@RestController
@RequestMapping("/api/fields")
public class FieldAvailabilityController {

	private final FieldAvailabilityService fieldAvailabilityService;

	public FieldAvailabilityController(FieldAvailabilityService fieldAvailabilityService) {
		this.fieldAvailabilityService = fieldAvailabilityService;
	}

	@GetMapping("/{fieldId}/availability")
	public List<AvailabilitySlotResponse> getAvailability(
			@PathVariable Long fieldId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return fieldAvailabilityService.getAvailability(fieldId, date);
	}
}
