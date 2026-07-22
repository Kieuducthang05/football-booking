package com.footballbooking.field.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.field.application.FieldService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner")
public class OwnerFieldController {

	private final FieldService fieldService;

	public OwnerFieldController(FieldService fieldService) {
		this.fieldService = fieldService;
	}

	@PostMapping("/stadiums/{stadiumId}/fields")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<FieldResponse> create(
			@PathVariable Long stadiumId,
			@Valid @RequestBody UpsertFieldRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(fieldService.create(stadiumId, request));
	}

	@GetMapping("/stadiums/{stadiumId}/fields")
	public List<FieldResponse> list(@PathVariable Long stadiumId) {
		return fieldService.list(stadiumId);
	}

	@PutMapping("/fields/{id}")
	public FieldResponse update(
			@PathVariable Long id,
			@Valid @RequestBody UpsertFieldRequest request) {
		return fieldService.update(id, request);
	}

	@PatchMapping("/fields/{id}/status")
	public FieldResponse changeStatus(
			@PathVariable Long id,
			@Valid @RequestBody ChangeFieldStatusRequest request) {
		return fieldService.changeStatus(id, request);
	}

	@DeleteMapping("/fields/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> deactivate(@PathVariable Long id) {
		fieldService.deactivate(id);
		return ResponseEntity.noContent().build();
	}
}
