package com.footballbooking.stadium.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.stadium.application.StadiumService;

@RestController
@RequestMapping("/api/stadiums")
public class PublicStadiumController {

	private final StadiumService stadiumService;

	public PublicStadiumController(StadiumService stadiumService) {
		this.stadiumService = stadiumService;
	}

	@GetMapping
	public List<StadiumResponse> list() {
		return stadiumService.listPublic();
	}

	@GetMapping("/{id}")
	public StadiumResponse get(@PathVariable Long id) {
		return stadiumService.getPublic(id);
	}
}
