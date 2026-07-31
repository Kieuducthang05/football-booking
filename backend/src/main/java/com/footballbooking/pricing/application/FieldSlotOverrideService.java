package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.api.FieldSlotOverrideResponse;
import com.footballbooking.pricing.api.UpsertFieldSlotOverrideRequest;
import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.pricing.domain.SlotOverrideScope;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;

@Service
public class FieldSlotOverrideService {

	private final FieldSlotOverrideRepository overrideRepository;
	private final FieldSlotTemplateRepository templateRepository;
	private final FieldRepository fieldRepository;
	private final CurrentUserProvider currentUserProvider;
	private final FieldSlotGenerationService generationService;

	public FieldSlotOverrideService(
			FieldSlotOverrideRepository overrideRepository,
			FieldSlotTemplateRepository templateRepository,
			FieldRepository fieldRepository,
			CurrentUserProvider currentUserProvider,
			FieldSlotGenerationService generationService) {
		this.overrideRepository = overrideRepository;
		this.templateRepository = templateRepository;
		this.fieldRepository = fieldRepository;
		this.currentUserProvider = currentUserProvider;
		this.generationService = generationService;
	}

	@Transactional
	public FieldSlotOverrideResponse create(
			Long fieldId,
			UpsertFieldSlotOverrideRequest request) {
		Field field = requireOwnedFieldForUpdate(fieldId);
		FieldSlotTemplate template = validateAndLoadTemplate(fieldId, request);
		ensureUnique(fieldId, null, request);
		FieldSlotOverride override = FieldSlotOverride.create(
				field,
				request.specificDate(),
				request.scope(),
				template,
				request.availabilityStatus(),
				request.overridePrice(),
				normalizeReason(request.reason()));
		return FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(override));
	}

	@Transactional(readOnly = true)
	public List<FieldSlotOverrideResponse> list(Long fieldId, LocalDate from, LocalDate to) {
		requireOwnedField(fieldId);
		if (from == null || to == null || from.isAfter(to)) {
			throw invalid("Override date range is invalid");
		}
		return overrideRepository
				.findAllByFieldIdAndSpecificDateBetweenOrderBySpecificDateAscIdAsc(fieldId, from, to)
				.stream()
				.map(FieldSlotOverrideResponse::from)
				.toList();
	}

	@Transactional
	public FieldSlotOverrideResponse update(
			Long fieldId,
			Long overrideId,
			UpsertFieldSlotOverrideRequest request) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotOverride override = requireOwnedOverride(fieldId, overrideId);
		FieldSlotTemplate template = validateAndLoadTemplate(fieldId, request);
		ensureUnique(fieldId, overrideId, request);
		override.update(
				request.specificDate(),
				request.scope(),
				template,
				request.availabilityStatus(),
				request.overridePrice(),
				normalizeReason(request.reason()));
		return FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(override));
	}

	@Transactional
	public void delete(Long fieldId, Long overrideId) {
		requireOwnedFieldForUpdate(fieldId);
		overrideRepository.delete(requireOwnedOverride(fieldId, overrideId));
		overrideRepository.flush();
	}

	private FieldSlotTemplate validateAndLoadTemplate(
			Long fieldId,
			UpsertFieldSlotOverrideRequest request) {
		if (!request.availabilityStatus().canBePersistedAsOverride()) {
			throw invalid("Override status must be AVAILABLE, BLOCKED, MAINTENANCE or CLOSED");
		}
		if (request.overridePrice() != null) {
			generationService.validatePrice(request.overridePrice());
		}
		if (request.scope() == SlotOverrideScope.FULL_DAY) {
			if (request.slotTemplateId() != null) {
				throw invalid("A full-day override must not reference a slot template");
			}
			return null;
		}
		if (request.slotTemplateId() == null) {
			throw invalid("A slot override must reference a slot template");
		}
		return templateRepository.findByIdAndFieldId(request.slotTemplateId(), fieldId)
				.orElseThrow(() -> new ResourceNotFoundException("Slot template not found"));
	}

	private void ensureUnique(
			Long fieldId,
			Long excludedOverrideId,
			UpsertFieldSlotOverrideRequest request) {
		boolean duplicate = overrideRepository
				.findAllByFieldIdAndSpecificDateOrderByIdAsc(fieldId, request.specificDate())
				.stream()
				.filter(existing -> !existing.getId().equals(excludedOverrideId))
				.anyMatch(existing -> existing.getScope() == request.scope()
						&& (request.scope() == SlotOverrideScope.FULL_DAY
								|| existing.getSlotTemplate().getId().equals(request.slotTemplateId())));
		if (duplicate) {
			throw new BusinessException(
					"INVALID_SLOT_OVERRIDE",
					"An override already exists for the requested date and scope",
					HttpStatus.CONFLICT);
		}
	}

	private Field requireOwnedField(Long fieldId) {
		return fieldRepository.findByIdAndStadiumOwnerId(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private Field requireOwnedFieldForUpdate(Long fieldId) {
		return fieldRepository.findOwnedByIdForUpdate(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private FieldSlotOverride requireOwnedOverride(Long fieldId, Long overrideId) {
		return overrideRepository.findOwnedById(
				overrideId,
				fieldId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Slot override not found"));
	}

	private String normalizeReason(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim().replaceAll("\\s+", " ");
	}

	private BusinessException invalid(String message) {
		return new BusinessException("INVALID_SLOT_OVERRIDE", message, HttpStatus.BAD_REQUEST);
	}
}
