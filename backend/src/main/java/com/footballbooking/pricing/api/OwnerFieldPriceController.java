package com.footballbooking.pricing.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.pricing.application.FieldPriceService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner")
public class OwnerFieldPriceController {

	private final FieldPriceService fieldPriceService;

	public OwnerFieldPriceController(FieldPriceService fieldPriceService) {
		this.fieldPriceService = fieldPriceService;
	}

	@PostMapping("/fields/{id}/prices")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<FieldPriceResponse> create(
			@PathVariable Long id,
			@Valid @RequestBody UpsertFieldPriceRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(fieldPriceService.create(id, request));
	}

	@GetMapping("/fields/{id}/prices")
	public List<FieldPriceResponse> list(@PathVariable Long id) {
		return fieldPriceService.list(id);
	}

	@PutMapping("/field-prices/{priceId}")
	public FieldPriceResponse update(
			@PathVariable Long priceId,
			@Valid @RequestBody UpsertFieldPriceRequest request) {
		return fieldPriceService.update(priceId, request);
	}

	@DeleteMapping("/field-prices/{priceId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> delete(@PathVariable Long priceId) {
		fieldPriceService.delete(priceId);
		return ResponseEntity.noContent().build();
	}
}
