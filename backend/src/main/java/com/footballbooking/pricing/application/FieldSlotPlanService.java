package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.api.BulkUpdateSlotPriceRequest;
import com.footballbooking.pricing.api.ChangeSlotPlanStatusRequest;
import com.footballbooking.pricing.api.CopySlotPlanRequest;
import com.footballbooking.pricing.api.CreateFieldSlotPlanRequest;
import com.footballbooking.pricing.api.CreateSlotPlanVersionRequest;
import com.footballbooking.pricing.api.FieldSlotPlanDetailResponse;
import com.footballbooking.pricing.api.FieldSlotPlanSummaryResponse;
import com.footballbooking.pricing.api.FieldSlotTemplateRequest;
import com.footballbooking.pricing.api.FieldSlotTemplateResponse;
import com.footballbooking.pricing.api.GenerateSlotPreviewRequest;
import com.footballbooking.pricing.api.SlotPlanPreviewResponse;
import com.footballbooking.pricing.api.UpdateFieldSlotPlanRequest;
import com.footballbooking.pricing.api.UpdateSlotTemplateRequest;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlan.TemplateDefinition;
import com.footballbooking.pricing.domain.FieldSlotPlanStatus;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;

@Service
public class FieldSlotPlanService {

	private final FieldSlotPlanRepository planRepository;
	private final FieldSlotTemplateRepository templateRepository;
	private final StadiumOperatingHoursRepository operatingHoursRepository;
	private final BookingRepository bookingRepository;
	private final FieldRepository fieldRepository;
	private final CurrentUserProvider currentUserProvider;
	private final FieldSlotGenerationService generationService;

	public FieldSlotPlanService(
			FieldSlotPlanRepository planRepository,
			FieldSlotTemplateRepository templateRepository,
			StadiumOperatingHoursRepository operatingHoursRepository,
			BookingRepository bookingRepository,
			FieldRepository fieldRepository,
			CurrentUserProvider currentUserProvider,
			FieldSlotGenerationService generationService) {
		this.planRepository = planRepository;
		this.templateRepository = templateRepository;
		this.operatingHoursRepository = operatingHoursRepository;
		this.bookingRepository = bookingRepository;
		this.fieldRepository = fieldRepository;
		this.currentUserProvider = currentUserProvider;
		this.generationService = generationService;
	}

	@Transactional(readOnly = true)
	public SlotPlanPreviewResponse preview(Long fieldId, GenerateSlotPreviewRequest request) {
		requireOwnedField(fieldId);
		return generationService.generate(request);
	}

	@Transactional
	public FieldSlotPlanDetailResponse create(Long fieldId, CreateFieldSlotPlanRequest request) {
		Field field = requireOwnedFieldForUpdate(fieldId);
		validatePlanInput(
				request.name(),
				request.durationMinutes(),
				request.breakMinutes(),
				request.windowStartTime(),
				request.windowEndTime(),
				request.effectiveFrom(),
				request.effectiveTo(),
				request.slots());
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field,
				normalizeName(request.name()),
				request.durationMinutes(),
				request.breakMinutes(),
				request.windowStartTime(),
				request.windowEndTime(),
				request.effectiveFrom(),
				request.effectiveTo());
		plan.replaceDays(request.days());
		plan.replaceTemplates(toDefinitions(request.slots()));
		return FieldSlotPlanDetailResponse.from(planRepository.saveAndFlush(plan));
	}

	@Transactional(readOnly = true)
	public List<FieldSlotPlanSummaryResponse> list(Long fieldId) {
		requireOwnedField(fieldId);
		return planRepository.findAllOwnedByField(fieldId, currentUserProvider.requireUserId())
				.stream()
				.map(FieldSlotPlanSummaryResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public FieldSlotPlanDetailResponse get(Long fieldId, Long planId) {
		return FieldSlotPlanDetailResponse.from(requireOwnedPlan(fieldId, planId));
	}

	@Transactional
	public FieldSlotPlanDetailResponse update(
			Long fieldId,
			Long planId,
			UpdateFieldSlotPlanRequest request) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan plan = requireOwnedPlanForUpdate(fieldId, planId);
		requireVersion(plan.getVersion(), request.version());
		validatePlanInput(
				request.name(),
				request.durationMinutes(),
				request.breakMinutes(),
				request.windowStartTime(),
				request.windowEndTime(),
				request.effectiveFrom(),
				request.effectiveTo(),
				request.slots());
		plan.updateDraft(
				normalizeName(request.name()),
				request.durationMinutes(),
				request.breakMinutes(),
				request.windowStartTime(),
				request.windowEndTime(),
				request.effectiveFrom(),
				request.effectiveTo());
		plan.replaceDays(request.days());
		plan.replaceTemplates(toDefinitions(request.slots()));
		return FieldSlotPlanDetailResponse.from(planRepository.saveAndFlush(plan));
	}

	@Transactional
	public void delete(Long fieldId, Long planId) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan plan = requireOwnedPlanForUpdate(fieldId, planId);
		if (plan.getStatus() != FieldSlotPlanStatus.DRAFT
				|| bookingRepository.existsBySlotTemplatePlanId(planId)) {
			throw conflict(
					"SLOT_PLAN_HAS_BOOKINGS",
					"Only an unused draft slot plan can be deleted; deactivate published plans");
		}
		planRepository.delete(plan);
		planRepository.flush();
	}

	@Transactional
	public FieldSlotPlanDetailResponse publish(Long fieldId, Long planId) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan plan = requireOwnedPlanForUpdate(fieldId, planId);
		validateForPublish(plan);
		FieldSlotPlan source = plan.getSourcePlan();
		if (source != null) {
			if (source.getStatus() != FieldSlotPlanStatus.PUBLISHED
					|| !plan.getEffectiveFrom().isAfter(source.getEffectiveFrom())) {
				throw conflict(
						"SLOT_PLAN_CONFLICT",
						"A new version must start after its published source plan");
			}
			source.endBefore(plan.getEffectiveFrom());
			planRepository.save(source);
		}
		plan.publish();
		return FieldSlotPlanDetailResponse.from(planRepository.saveAndFlush(plan));
	}

	@Transactional
	public FieldSlotPlanDetailResponse changeStatus(
			Long fieldId,
			Long planId,
			ChangeSlotPlanStatusRequest request) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan plan = requireOwnedPlanForUpdate(fieldId, planId);
		requireVersion(plan.getVersion(), request.version());
		if (request.status() != FieldSlotPlanStatus.INACTIVE) {
			throw new BusinessException(
					"SLOT_PLAN_NOT_ACTIVE",
					"Use the publish endpoint to publish a slot plan",
					HttpStatus.BAD_REQUEST);
		}
		plan.deactivate();
		return FieldSlotPlanDetailResponse.from(planRepository.saveAndFlush(plan));
	}

	@Transactional
	public FieldSlotPlanDetailResponse copy(
			Long fieldId,
			Long planId,
			CopySlotPlanRequest request) {
		FieldSlotPlan source = requireOwnedPlan(fieldId, planId);
		Field targetField = requireOwnedFieldForUpdate(request.targetFieldId());
		validateDateRange(request.effectiveFrom(), request.effectiveTo());
		FieldSlotPlan copy = FieldSlotPlan.createDraft(
				targetField,
				normalizeName(request.name()),
				source.getDurationMinutes(),
				source.getBreakMinutes(),
				source.getWindowStartTime(),
				source.getWindowEndTime(),
				request.effectiveFrom(),
				request.effectiveTo());
		copy.copyScheduleFrom(source);
		if (request.days() != null && !request.days().isEmpty()) {
			copy.replaceDays(request.days());
		}
		return FieldSlotPlanDetailResponse.from(planRepository.saveAndFlush(copy));
	}

	@Transactional
	public FieldSlotPlanDetailResponse createVersion(
			Long fieldId,
			Long planId,
			CreateSlotPlanVersionRequest request) {
		Field targetField = requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan source = requireOwnedPlanForUpdate(fieldId, planId);
		if (source.getStatus() != FieldSlotPlanStatus.PUBLISHED) {
			throw conflict("SLOT_PLAN_NOT_ACTIVE", "Only a published plan can be versioned");
		}
		if (!request.effectiveFrom().isAfter(source.getEffectiveFrom())) {
			throw new BusinessException(
					"INVALID_SLOT_WINDOW",
					"The new version effective date must be after the source plan",
					HttpStatus.BAD_REQUEST);
		}
		FieldSlotPlan version = FieldSlotPlan.createVersion(
				targetField,
				source,
				normalizeName(request.name()),
				request.effectiveFrom());
		version.copyScheduleFrom(source);
		return FieldSlotPlanDetailResponse.from(planRepository.saveAndFlush(version));
	}

	@Transactional
	public FieldSlotPlanDetailResponse bulkUpdatePrice(
			Long fieldId,
			Long planId,
			BulkUpdateSlotPriceRequest request) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan plan = requireOwnedPlanForUpdate(fieldId, planId);
		requireVersion(plan.getVersion(), request.version());
		generationService.validatePrice(request.priceAmount());
		Set<Long> requestedIds = request.slotIds() == null
				? Set.of()
				: new HashSet<>(request.slotIds());
		boolean updateAll = requestedIds.isEmpty();
		int updated = 0;
		for (FieldSlotTemplate template : plan.getTemplates()) {
			if (updateAll || requestedIds.contains(template.getId())) {
				template.changePrice(request.priceAmount());
				updated++;
			}
		}
		if (!updateAll && updated != requestedIds.size()) {
			throw notFound("Slot template not found");
		}
		planRepository.flush();
		return FieldSlotPlanDetailResponse.from(plan);
	}

	@Transactional
	public FieldSlotTemplateResponse updateTemplate(
			Long fieldId,
			Long planId,
			Long templateId,
			UpdateSlotTemplateRequest request) {
		requireOwnedFieldForUpdate(fieldId);
		FieldSlotPlan plan = requireOwnedPlanForUpdate(fieldId, planId);
		requireVersion(plan.getVersion(), request.planVersion());
		FieldSlotTemplate template = templateRepository.findByIdAndFieldId(templateId, fieldId)
				.filter(candidate -> candidate.getPlan().getId().equals(planId))
				.orElseThrow(() -> notFound("Slot template not found"));
		requireVersion(template.getVersion(), request.slotVersion());
		generationService.validatePrice(request.priceAmount());
		boolean startChanged = !template.getStartTime().equals(request.startTime());
		if (startChanged && plan.getStatus() != FieldSlotPlanStatus.DRAFT) {
			throw conflict(
					"SLOT_PLAN_HAS_BOOKINGS",
					"Create a future plan version to change published slot times");
		}
		if (startChanged) {
			template.changeStartTime(request.startTime());
		}
		template.changePrice(request.priceAmount());
		template.changeBookable(request.bookable());
		validateTemplateLayout(plan);
		return FieldSlotTemplateResponse.from(templateRepository.saveAndFlush(template));
	}

	private void validateForPublish(FieldSlotPlan plan) {
		if (plan.getStatus() != FieldSlotPlanStatus.DRAFT) {
			throw conflict("SLOT_PLAN_NOT_ACTIVE", "Only a draft slot plan can be published");
		}
		if (plan.getDays().isEmpty()) {
			throw new BusinessException(
					"INVALID_SLOT_WINDOW",
					"Select at least one day of the week",
					HttpStatus.BAD_REQUEST);
		}
		if (plan.getTemplates().isEmpty()) {
			throw new BusinessException(
					"INVALID_SLOT_WINDOW",
					"Create at least one slot before publishing",
					HttpStatus.BAD_REQUEST);
		}
		validateTemplateLayout(plan);
		for (DayOfWeek day : plan.getDayValues()) {
			StadiumOperatingHours hours = operatingHoursRepository
					.findByStadiumIdAndDayOfWeek(plan.getField().getStadium().getId(), day)
					.orElseThrow(() -> outsideOperatingHours(day));
			if (hours.isClosed()
					|| plan.getWindowStartTime().isBefore(hours.getOpenTime())
					|| plan.getWindowEndTime().isAfter(hours.getCloseTime())) {
				throw outsideOperatingHours(day);
			}
		}

		List<FieldSlotPlan> conflicts = planRepository.findPotentialConflicts(
				plan.getField().getId(),
				plan.getId(),
				plan.getEffectiveFrom(),
				plan.getEffectiveTo(),
				new ArrayList<>(plan.getDayValues()),
				FieldSlotPlanStatus.PUBLISHED);
		boolean hasConflict = conflicts.stream()
				.filter(candidate -> plan.getSourcePlan() == null
						|| !candidate.getId().equals(plan.getSourcePlan().getId()))
				.anyMatch(candidate -> timesOverlap(
						candidate.getWindowStartTime(),
						candidate.getWindowEndTime(),
						plan.getWindowStartTime(),
						plan.getWindowEndTime()));
		if (hasConflict) {
			throw conflict(
					"SLOT_PLAN_CONFLICT",
					"A published slot plan already covers the requested days and date range");
		}
	}

	private void validatePlanInput(
			String name,
			int durationMinutes,
			int breakMinutes,
			LocalTime windowStartTime,
			LocalTime windowEndTime,
			LocalDate effectiveFrom,
			LocalDate effectiveTo,
			List<FieldSlotTemplateRequest> slots) {
		if (name == null || name.isBlank()) {
			throw new BusinessException(
					"INVALID_SLOT_WINDOW",
					"Slot plan name is required",
					HttpStatus.BAD_REQUEST);
		}
		generationService.validateDuration(durationMinutes);
		generationService.validateBreak(breakMinutes);
		generationService.validateWindow(windowStartTime, windowEndTime);
		validateDateRange(effectiveFrom, effectiveTo);
		for (FieldSlotTemplateRequest slot : slots) {
			generationService.validatePrice(slot.priceAmount());
			if (slot.displayOrder() < 0) {
				throw new BusinessException(
						"INVALID_SLOT_WINDOW",
						"Slot display order must not be negative",
						HttpStatus.BAD_REQUEST);
			}
			LocalTime endTime = slot.startTime().plusMinutes(durationMinutes);
			if (!endTime.isAfter(slot.startTime())
					|| slot.startTime().isBefore(windowStartTime)
					|| endTime.isAfter(windowEndTime)) {
				throw new BusinessException(
						"INVALID_SLOT_WINDOW",
						"Every slot must fit completely inside the plan window",
						HttpStatus.BAD_REQUEST);
			}
		}
		validateDefinitions(toDefinitions(slots), durationMinutes);
	}

	private void validateDateRange(LocalDate effectiveFrom, LocalDate effectiveTo) {
		if (effectiveFrom == null || (effectiveTo != null && effectiveFrom.isAfter(effectiveTo))) {
			throw new BusinessException(
					"INVALID_SLOT_WINDOW",
					"Slot plan effective date range is invalid",
					HttpStatus.BAD_REQUEST);
		}
	}

	private void validateTemplateLayout(FieldSlotPlan plan) {
		for (FieldSlotTemplate template : plan.getTemplates()) {
			generationService.validatePrice(template.getPriceAmount());
			long actualDuration = Duration.between(
					template.getStartTime(),
					template.getEndTime()).toMinutes();
			if (actualDuration != plan.getDurationMinutes()) {
				throw conflict(
						"INVALID_SLOT_DURATION",
						"Every slot must use the plan duration");
			}
			if (template.getStartTime().isBefore(plan.getWindowStartTime())
					|| template.getEndTime().isAfter(plan.getWindowEndTime())) {
				throw conflict(
						"INVALID_SLOT_WINDOW",
						"Every slot must fit completely inside the plan window");
			}
		}
		validateDefinitions(
				plan.getTemplates().stream()
						.map(template -> new TemplateDefinition(
								template.getStartTime(),
								template.getPriceAmount(),
								template.isBookable(),
								template.getDisplayOrder()))
						.toList(),
				plan.getDurationMinutes());
	}

	private void validateDefinitions(List<TemplateDefinition> definitions, int durationMinutes) {
		List<TemplateDefinition> sorted = definitions.stream()
				.sorted(Comparator.comparing(TemplateDefinition::startTime))
				.toList();
		for (int index = 1; index < sorted.size(); index++) {
			LocalTime previousEnd = sorted.get(index - 1).startTime().plusMinutes(durationMinutes);
			if (sorted.get(index).startTime().isBefore(previousEnd)) {
				throw conflict("SLOT_OVERLAP", "Slot templates must not overlap");
			}
		}
	}

	private List<TemplateDefinition> toDefinitions(List<FieldSlotTemplateRequest> requests) {
		return requests.stream()
				.map(slot -> new TemplateDefinition(
						slot.startTime(),
						slot.priceAmount(),
						slot.bookable(),
						slot.displayOrder()))
				.toList();
	}

	private boolean timesOverlap(
			LocalTime firstStart,
			LocalTime firstEnd,
			LocalTime secondStart,
			LocalTime secondEnd) {
		return firstStart.isBefore(secondEnd) && firstEnd.isAfter(secondStart);
	}

	private String normalizeName(String value) {
		return value.trim().replaceAll("\\s+", " ");
	}

	private Field requireOwnedField(Long fieldId) {
		return fieldRepository.findByIdAndStadiumOwnerId(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> notFound("Field not found"));
	}

	private Field requireOwnedFieldForUpdate(Long fieldId) {
		return fieldRepository.findOwnedByIdForUpdate(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> notFound("Field not found"));
	}

	private FieldSlotPlan requireOwnedPlan(Long fieldId, Long planId) {
		return planRepository.findOwnedById(planId, fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> notFound("Slot plan not found"));
	}

	private FieldSlotPlan requireOwnedPlanForUpdate(Long fieldId, Long planId) {
		return planRepository.findOwnedByIdForUpdate(
				planId,
				fieldId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> notFound("Slot plan not found"));
	}

	private void requireVersion(long actual, long requested) {
		if (actual != requested) {
			throw conflict(
					"SLOT_PLAN_CONFLICT",
					"The slot plan changed; reload it before saving again");
		}
	}

	private BusinessException outsideOperatingHours(DayOfWeek day) {
		return conflict(
				"SLOT_PLAN_OUTSIDE_OPERATING_HOURS",
				"The slot plan is outside stadium operating hours for " + day);
	}

	private BusinessException conflict(String code, String message) {
		return new BusinessException(code, message, HttpStatus.CONFLICT);
	}

	private ResourceNotFoundException notFound(String message) {
		return new ResourceNotFoundException(message);
	}
}
