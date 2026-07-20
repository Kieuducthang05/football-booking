package com.footballbooking.pricing.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.api.FieldPriceResponse;
import com.footballbooking.pricing.api.UpsertFieldPriceRequest;
import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;

@Service
public class FieldPriceService {

	private final FieldPriceRepository fieldPriceRepository;
	private final FieldRepository fieldRepository;
	private final CurrentUserProvider currentUserProvider;

	public FieldPriceService(
			FieldPriceRepository fieldPriceRepository,
			FieldRepository fieldRepository,
			CurrentUserProvider currentUserProvider) {
		this.fieldPriceRepository = fieldPriceRepository;
		this.fieldRepository = fieldRepository;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public FieldPriceResponse create(Long fieldId, UpsertFieldPriceRequest request) {
		Field field = requireOwnedFieldForUpdate(fieldId);
		validate(request);
		ensureNoOverlap(fieldId, null, request);
		FieldPrice price = FieldPrice.create(
				field,
				request.dayOfWeek(),
				request.startTime(),
				request.endTime(),
				request.pricePerHour(),
				request.effectiveFrom(),
				request.effectiveTo(),
				request.status());
		return FieldPriceResponse.from(fieldPriceRepository.saveAndFlush(price));
	}

	@Transactional(readOnly = true)
	public List<FieldPriceResponse> list(Long fieldId) {
		requireOwnedField(fieldId);
		return fieldPriceRepository
				.findAllByFieldIdOrderByDayOfWeekAscStartTimeAscEffectiveFromDesc(fieldId)
				.stream()
				.map(FieldPriceResponse::from)
				.toList();
	}

	@Transactional
	public FieldPriceResponse update(Long priceId, UpsertFieldPriceRequest request) {
		FieldPrice price = requireOwnedPrice(priceId);
		requireOwnedFieldForUpdate(price.getField().getId());
		validate(request);
		ensureNoOverlap(price.getField().getId(), priceId, request);
		price.update(
				request.dayOfWeek(),
				request.startTime(),
				request.endTime(),
				request.pricePerHour(),
				request.effectiveFrom(),
				request.effectiveTo(),
				request.status());
		return FieldPriceResponse.from(fieldPriceRepository.saveAndFlush(price));
	}

	@Transactional
	public void delete(Long priceId) {
		FieldPrice price = requireOwnedPrice(priceId);
		requireOwnedFieldForUpdate(price.getField().getId());
		fieldPriceRepository.delete(price);
		fieldPriceRepository.flush();
	}

	private Field requireOwnedField(Long fieldId) {
		return fieldRepository.findByIdAndStadiumOwnerId(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private Field requireOwnedFieldForUpdate(Long fieldId) {
		return fieldRepository.findOwnedByIdForUpdate(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private FieldPrice requireOwnedPrice(Long priceId) {
		return fieldPriceRepository.findByIdAndFieldStadiumOwnerId(
				priceId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field price not found"));
	}

	private void validate(UpsertFieldPriceRequest request) {
		if (!request.startTime().isBefore(request.endTime())) {
			throw new BusinessException(
					"INVALID_PRICE_TIME_RANGE",
					"Start time must be before end time",
					HttpStatus.BAD_REQUEST);
		}
		if (request.effectiveTo() != null && request.effectiveFrom().isAfter(request.effectiveTo())) {
			throw new BusinessException(
					"INVALID_PRICE_EFFECTIVE_RANGE",
					"Effective from must not be after effective to",
					HttpStatus.BAD_REQUEST);
		}
	}

	private void ensureNoOverlap(Long fieldId, Long excludedPriceId, UpsertFieldPriceRequest request) {
		if (request.status() != FieldPriceStatus.ACTIVE) {
			return;
		}
		boolean overlaps = fieldPriceRepository
				.findAllByFieldIdAndDayOfWeekAndStatus(
						fieldId,
						request.dayOfWeek(),
						FieldPriceStatus.ACTIVE)
				.stream()
				.filter(existing -> !existing.getId().equals(excludedPriceId))
				.anyMatch(existing -> timesOverlap(
						existing.getStartTime(),
						existing.getEndTime(),
						request.startTime(),
						request.endTime())
						&& datesOverlap(
								existing.getEffectiveFrom(),
								existing.getEffectiveTo(),
								request.effectiveFrom(),
								request.effectiveTo()));
		if (overlaps) {
			throw new BusinessException(
					"FIELD_PRICE_OVERLAP",
					"An active price rule overlaps the requested time and effective date range",
					HttpStatus.CONFLICT);
		}
	}

	private boolean timesOverlap(
			LocalTime firstStart,
			LocalTime firstEnd,
			LocalTime secondStart,
			LocalTime secondEnd) {
		return firstStart.isBefore(secondEnd) && firstEnd.isAfter(secondStart);
	}

	private boolean datesOverlap(
			LocalDate firstStart,
			LocalDate firstEnd,
			LocalDate secondStart,
			LocalDate secondEnd) {
		return (firstEnd == null || !firstEnd.isBefore(secondStart))
				&& (secondEnd == null || !secondEnd.isBefore(firstStart));
	}
}
