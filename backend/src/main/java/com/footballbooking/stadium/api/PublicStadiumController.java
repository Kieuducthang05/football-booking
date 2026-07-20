package com.footballbooking.stadium.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.api.PageResponse;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.stadium.application.StadiumService;

@RestController
@RequestMapping("/api/stadiums")
public class PublicStadiumController {

	private final StadiumService stadiumService;

	public PublicStadiumController(StadiumService stadiumService) {
		this.stadiumService = stadiumService;
	}

	@GetMapping
	public PageResponse<PublicStadiumSummaryResponse> list(
			@RequestParam(required = false) String keyword,
			@RequestParam(required = false) String city,
			@RequestParam(required = false) String district,
			@RequestParam(required = false) FieldType fieldType,
			@RequestParam(required = false) BigDecimal minPrice,
			@RequestParam(required = false) BigDecimal maxPrice,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size,
			@RequestParam(defaultValue = "createdAt,desc") String sort) {
		return stadiumService.searchPublic(
				keyword, city, district, fieldType, minPrice, maxPrice, date, page, size, sort);
	}

	@GetMapping("/{id}")
	public PublicStadiumDetailResponse get(@PathVariable Long id) {
		return stadiumService.getPublic(id);
	}

	@GetMapping("/{id}/fields")
	public List<PublicFieldResponse> listFields(@PathVariable Long id) {
		return stadiumService.listPublicFields(id);
	}
}
