package com.footballbooking.booking.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.booking.application.StadiumAvailabilityService;

@RestController
@RequestMapping("/api/stadiums")
public class StadiumAvailabilityController {

	private final StadiumAvailabilityService stadiumAvailabilityService;

	public StadiumAvailabilityController(StadiumAvailabilityService stadiumAvailabilityService) {
		this.stadiumAvailabilityService = stadiumAvailabilityService;
	}

	@GetMapping("/{stadiumId}/availability")
	public List<StadiumAvailabilitySlotResponse> getAvailability(
			@PathVariable Long stadiumId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return stadiumAvailabilityService.getAvailability(stadiumId, date);
	}
}
