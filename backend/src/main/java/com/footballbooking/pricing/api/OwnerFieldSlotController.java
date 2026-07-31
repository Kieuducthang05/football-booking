package com.footballbooking.pricing.api;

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

import com.footballbooking.pricing.application.FieldSlotPlanService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner/fields/{fieldId}/slot-plans")
public class OwnerFieldSlotController {

	private final FieldSlotPlanService slotPlanService;

	public OwnerFieldSlotController(FieldSlotPlanService slotPlanService) {
		this.slotPlanService = slotPlanService;
	}

	@PostMapping("/preview")
	public SlotPlanPreviewResponse preview(
			@PathVariable Long fieldId,
			@Valid @RequestBody GenerateSlotPreviewRequest request) {
		return slotPlanService.preview(fieldId, request);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<FieldSlotPlanDetailResponse> create(
			@PathVariable Long fieldId,
			@Valid @RequestBody CreateFieldSlotPlanRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(slotPlanService.create(fieldId, request));
	}

	@GetMapping
	public List<FieldSlotPlanSummaryResponse> list(@PathVariable Long fieldId) {
		return slotPlanService.list(fieldId);
	}

	@GetMapping("/{planId}")
	public FieldSlotPlanDetailResponse get(
			@PathVariable Long fieldId,
			@PathVariable Long planId) {
		return slotPlanService.get(fieldId, planId);
	}

	@PutMapping("/{planId}")
	public FieldSlotPlanDetailResponse update(
			@PathVariable Long fieldId,
			@PathVariable Long planId,
			@Valid @RequestBody UpdateFieldSlotPlanRequest request) {
		return slotPlanService.update(fieldId, planId, request);
	}

	@DeleteMapping("/{planId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> delete(
			@PathVariable Long fieldId,
			@PathVariable Long planId) {
		slotPlanService.delete(fieldId, planId);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{planId}/publish")
	public FieldSlotPlanDetailResponse publish(
			@PathVariable Long fieldId,
			@PathVariable Long planId) {
		return slotPlanService.publish(fieldId, planId);
	}

	@PatchMapping("/{planId}/status")
	public FieldSlotPlanDetailResponse changeStatus(
			@PathVariable Long fieldId,
			@PathVariable Long planId,
			@Valid @RequestBody ChangeSlotPlanStatusRequest request) {
		return slotPlanService.changeStatus(fieldId, planId, request);
	}

	@PostMapping("/{planId}/copy")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<FieldSlotPlanDetailResponse> copy(
			@PathVariable Long fieldId,
			@PathVariable Long planId,
			@Valid @RequestBody CopySlotPlanRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(slotPlanService.copy(fieldId, planId, request));
	}

	@PostMapping("/{planId}/versions")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<FieldSlotPlanDetailResponse> createVersion(
			@PathVariable Long fieldId,
			@PathVariable Long planId,
			@Valid @RequestBody CreateSlotPlanVersionRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(slotPlanService.createVersion(fieldId, planId, request));
	}

	@PatchMapping("/{planId}/slots/prices")
	public FieldSlotPlanDetailResponse bulkUpdatePrice(
			@PathVariable Long fieldId,
			@PathVariable Long planId,
			@Valid @RequestBody BulkUpdateSlotPriceRequest request) {
		return slotPlanService.bulkUpdatePrice(fieldId, planId, request);
	}

	@PatchMapping("/{planId}/slots/{slotId}")
	public FieldSlotTemplateResponse updateTemplate(
			@PathVariable Long fieldId,
			@PathVariable Long planId,
			@PathVariable Long slotId,
			@Valid @RequestBody UpdateSlotTemplateRequest request) {
		return slotPlanService.updateTemplate(fieldId, planId, slotId, request);
	}
}
