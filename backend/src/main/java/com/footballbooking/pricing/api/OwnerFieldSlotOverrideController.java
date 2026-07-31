package com.footballbooking.pricing.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.pricing.application.FieldSlotOverrideService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner/fields/{fieldId}/slot-overrides")
public class OwnerFieldSlotOverrideController {

	private final FieldSlotOverrideService overrideService;

	public OwnerFieldSlotOverrideController(FieldSlotOverrideService overrideService) {
		this.overrideService = overrideService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<FieldSlotOverrideResponse> create(
			@PathVariable Long fieldId,
			@Valid @RequestBody UpsertFieldSlotOverrideRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(overrideService.create(fieldId, request));
	}

	@GetMapping
	public List<FieldSlotOverrideResponse> list(
			@PathVariable Long fieldId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return overrideService.list(fieldId, from, to);
	}

	@PutMapping("/{overrideId}")
	public FieldSlotOverrideResponse update(
			@PathVariable Long fieldId,
			@PathVariable Long overrideId,
			@Valid @RequestBody UpsertFieldSlotOverrideRequest request) {
		return overrideService.update(fieldId, overrideId, request);
	}

	@DeleteMapping("/{overrideId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> delete(
			@PathVariable Long fieldId,
			@PathVariable Long overrideId) {
		overrideService.delete(fieldId, overrideId);
		return ResponseEntity.noContent().build();
	}
}
