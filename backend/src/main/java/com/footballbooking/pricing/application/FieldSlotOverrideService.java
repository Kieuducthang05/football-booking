package com.footballbooking.pricing.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.occupancy.application.OccupancyClaim;
import com.footballbooking.occupancy.application.OccupancyCommandExecutionException;
import com.footballbooking.occupancy.application.OccupancyFailureKind;
import com.footballbooking.occupancy.application.OccupancyKey;
import com.footballbooking.occupancy.application.ReleaseOccupancyCommand;
import com.footballbooking.occupancy.application.ReleaseOccupancyWork;
import com.footballbooking.occupancy.application.ReplaceOccupancyCommand;
import com.footballbooking.occupancy.application.ReplaceOccupancyWork;
import com.footballbooking.occupancy.application.ReserveOccupancyCommand;
import com.footballbooking.occupancy.application.ReserveOccupancyWork;
import com.footballbooking.occupancy.application.UnifiedOccupancyCommandService;
import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.pricing.api.FieldSlotOverrideResponse;
import com.footballbooking.pricing.api.UpsertFieldSlotOverrideRequest;
import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.domain.SlotOverrideScope;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;

@Service
public class FieldSlotOverrideService {

	private static final String REPLACED_REASON = "Owner override replaced";
	private static final String DEACTIVATED_REASON = "Owner override deactivated";
	private static final String DELETED_REASON = "Owner override deleted";

	private final FieldSlotOverrideRepository overrideRepository;
	private final FieldSlotTemplateRepository templateRepository;
	private final FieldRepository fieldRepository;
	private final CurrentUserProvider currentUserProvider;
	private final FieldSlotGenerationService generationService;
	private final UnifiedOccupancyCommandService occupancyCommandService;
	private final Clock clock;
	private final TransactionTemplate transactionTemplate;

	public FieldSlotOverrideService(
			FieldSlotOverrideRepository overrideRepository,
			FieldSlotTemplateRepository templateRepository,
			FieldRepository fieldRepository,
			CurrentUserProvider currentUserProvider,
			FieldSlotGenerationService generationService,
			UnifiedOccupancyCommandService occupancyCommandService,
			Clock clock,
			PlatformTransactionManager transactionManager) {
		this.overrideRepository = overrideRepository;
		this.templateRepository = templateRepository;
		this.fieldRepository = fieldRepository;
		this.currentUserProvider = currentUserProvider;
		this.generationService = generationService;
		this.occupancyCommandService = occupancyCommandService;
		this.clock = clock;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
	}

	public FieldSlotOverrideResponse create(
			Long fieldId,
			UpsertFieldSlotOverrideRequest request) {
		Long ownerId = currentUserProvider.requireUserId();
		OccupancySourceType sourceType = requestedSourceType(request);
		if (sourceType == null) {
			return requireResult(transactionTemplate.execute(ignored -> {
				Field field = requireOwnedFieldForUpdate(fieldId, ownerId);
				OverrideTarget target = resolveTarget(fieldId, request);
				ensureUnique(fieldId, null, request);
				return FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(
						newOverride(field, request, target.template())));
			}));
		}

		ReserveOccupancyCommand command = new ReserveOccupancyCommand(
				UUID.randomUUID(), UUID.randomUUID(), sourceType,
				OccupancyActorType.USER, ownerId, UUID.randomUUID());
		return occupancyCommandService.reserve(
				command,
				new CreateReserveWork(fieldId, ownerId, request))
				.domainResult();
	}

	@Transactional(readOnly = true)
	public List<FieldSlotOverrideResponse> list(Long fieldId, LocalDate from, LocalDate to) {
		requireOwnedField(fieldId);
		if (from == null || to == null || from.isAfter(to)) {
			throw invalid("Override date range is invalid");
		}
		return overrideRepository
				.findAllByFieldIdAndSpecificDateBetweenAndDeletedAtIsNullOrderBySpecificDateAscIdAsc(
						fieldId, from, to)
				.stream()
				.map(FieldSlotOverrideResponse::from)
				.toList();
	}

	public FieldSlotOverrideResponse update(
			Long fieldId,
			Long overrideId,
			UpsertFieldSlotOverrideRequest request) {
		Long ownerId = currentUserProvider.requireUserId();
		FieldSlotOverride snapshot = requireOwnedOverride(fieldId, overrideId, ownerId);
		requireNotDeleted(snapshot);
		OccupancySourceType requestedType = requestedSourceType(request);
		boolean currentlyOccupying = activeSourceType(snapshot) != null;

		if (requestedType != null && currentlyOccupying) {
			return replace(fieldId, overrideId, ownerId, snapshot, request, requestedType);
		}
		if (requestedType != null) {
			return reserveExisting(fieldId, overrideId, ownerId, snapshot, request, requestedType);
		}
		if (currentlyOccupying) {
			return releaseToAvailable(fieldId, overrideId, ownerId, snapshot, request);
		}
		return requireResult(transactionTemplate.execute(ignored -> {
			FieldSlotOverride locked = requireOwnedOverrideForUpdate(
					fieldId, overrideId, ownerId);
			requireNotDeleted(locked);
			OverrideTarget target = resolveTarget(fieldId, request);
			ensureUnique(fieldId, overrideId, request);
			applyUpdate(locked, request, target.template());
			return FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(locked));
		}));
	}

	public void delete(Long fieldId, Long overrideId) {
		Long ownerId = currentUserProvider.requireUserId();
		FieldSlotOverride snapshot = requireOwnedOverride(fieldId, overrideId, ownerId);
		if (snapshot.isDeleted()) {
			return;
		}
		OccupancySourceType sourceType = activeSourceType(snapshot);
		if (sourceType == null) {
			requireResult(transactionTemplate.execute(ignored -> {
				FieldSlotOverride locked = requireOwnedOverrideForUpdate(
						fieldId, overrideId, ownerId);
				if (!locked.isDeleted()) {
					locked.retire(clock.instant());
					overrideRepository.saveAndFlush(locked);
				}
				return Boolean.TRUE;
			}));
			return;
		}

		OccupancyReference current = requireOccupancy(snapshot);
		ReleaseOccupancyCommand command = new ReleaseOccupancyCommand(
				current.getOccupancyId(), current.getSourceId(), current.getSourceType(),
				OccupancySourceAggregate.override(overrideId), OccupancyActorType.USER,
				ownerId, DELETED_REASON, UUID.randomUUID());
		try {
			occupancyCommandService.release(
					command,
					new DeleteReleaseWork(fieldId, overrideId, ownerId));
		}
		catch (OccupancyCommandExecutionException exception) {
			if (exception.getKind() == OccupancyFailureKind.STALE_COMMAND
					&& requireOwnedOverride(fieldId, overrideId, ownerId).isDeleted()) {
				return;
			}
			if (exception.getKind() == OccupancyFailureKind.STALE_COMMAND) {
				throw changed();
			}
			throw exception;
		}
	}

	private FieldSlotOverrideResponse replace(
			Long fieldId,
			Long overrideId,
			Long ownerId,
			FieldSlotOverride snapshot,
			UpsertFieldSlotOverrideRequest request,
			OccupancySourceType requestedType) {
		OccupancyReference current = requireOccupancy(snapshot);
		ReplaceOccupancyCommand command = new ReplaceOccupancyCommand(
				current.getOccupancyId(), current.getSourceType(), UUID.randomUUID(),
				current.getSourceId(), requestedType,
				OccupancySourceAggregate.override(overrideId), OccupancyActorType.USER,
				ownerId, releaseReason(request.reason(), REPLACED_REASON), UUID.randomUUID());
		try {
			return occupancyCommandService.replace(
					command,
					new UpdateReplaceWork(fieldId, overrideId, ownerId, request))
					.domainResult();
		}
		catch (OccupancyCommandExecutionException exception) {
			throw mapStale(exception);
		}
	}

	private FieldSlotOverrideResponse reserveExisting(
			Long fieldId,
			Long overrideId,
			Long ownerId,
			FieldSlotOverride snapshot,
			UpsertFieldSlotOverrideRequest request,
			OccupancySourceType requestedType) {
		OccupancyReference previous = snapshot.getOccupancyReference();
		UUID sourceId = previous == null ? UUID.randomUUID() : previous.getSourceId();
		ReserveOccupancyCommand command = new ReserveOccupancyCommand(
				UUID.randomUUID(), sourceId, requestedType,
				OccupancyActorType.USER, ownerId, UUID.randomUUID());
		try {
			return occupancyCommandService.reserve(
					command,
					new ExistingReserveWork(fieldId, overrideId, ownerId, request))
					.domainResult();
		}
		catch (OccupancyCommandExecutionException exception) {
			throw mapStale(exception);
		}
	}

	private FieldSlotOverrideResponse releaseToAvailable(
			Long fieldId,
			Long overrideId,
			Long ownerId,
			FieldSlotOverride snapshot,
			UpsertFieldSlotOverrideRequest request) {
		OccupancyReference current = requireOccupancy(snapshot);
		ReleaseOccupancyCommand command = new ReleaseOccupancyCommand(
				current.getOccupancyId(), current.getSourceId(), current.getSourceType(),
				OccupancySourceAggregate.override(overrideId), OccupancyActorType.USER,
				ownerId, releaseReason(request.reason(), DEACTIVATED_REASON),
				UUID.randomUUID());
		try {
			return occupancyCommandService.release(
					command,
					new UpdateReleaseWork(fieldId, overrideId, ownerId, request))
					.domainResult();
		}
		catch (OccupancyCommandExecutionException exception) {
			throw mapStale(exception);
		}
	}

	private OverrideTarget resolveTarget(
			Long fieldId,
			UpsertFieldSlotOverrideRequest request) {
		OccupancySourceType sourceType = requestedSourceType(request);
		if (request.overridePrice() != null) {
			generationService.validatePrice(request.overridePrice());
		}

		if (request.scope() == SlotOverrideScope.FULL_DAY) {
			if (request.slotTemplateId() != null) {
				throw invalid("A full-day override must not reference a slot template");
			}
			if (request.availabilityStatus() != SlotAvailabilityStatus.AVAILABLE
					&& request.availabilityStatus() != SlotAvailabilityStatus.CLOSED) {
				throw invalid("A full-day override must be AVAILABLE or CLOSED");
			}
			if (sourceType == null) {
				return new OverrideTarget(null, null, null);
			}
			Instant startAt = request.specificDate().atStartOfDay(
					BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
			Instant endAt = request.specificDate().plusDays(1).atStartOfDay(
					BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
			return new OverrideTarget(sourceType, null, new OccupancyClaim(
					fieldId, request.specificDate(), null, null, startAt, endAt));
		}

		if (request.slotTemplateId() == null) {
			throw invalid("A slot override must reference a slot template");
		}
		FieldSlotTemplate template = templateRepository
				.findByIdAndFieldId(request.slotTemplateId(), fieldId)
				.orElseThrow(() -> new ResourceNotFoundException("Slot template not found"));
		if (sourceType == null) {
			return new OverrideTarget(null, template, null);
		}
		var interval = BookingTemporalSnapshot.resolveFixedSlotInterval(
				request.specificDate(), template.getStartTime(), template.getEndTime());
		return new OverrideTarget(sourceType, template, new OccupancyClaim(
				fieldId, request.specificDate(), template.getPlan().getId(), template.getId(),
				interval.startAt(), interval.endAt()));
	}

	private OccupancySourceType requestedSourceType(UpsertFieldSlotOverrideRequest request) {
		if (!request.availabilityStatus().canBePersistedAsOverride()) {
			throw invalid("Override status must be AVAILABLE, BLOCKED, MAINTENANCE or CLOSED");
		}
		return switch (request.availabilityStatus()) {
			case AVAILABLE -> null;
			case BLOCKED, MAINTENANCE -> {
				if (request.scope() != SlotOverrideScope.SLOT) {
					throw invalid("Owner blocks and maintenance overrides must target a slot");
				}
				yield OccupancySourceType.OWNER_BLOCK;
			}
			case CLOSED -> OccupancySourceType.CLOSURE;
			default -> throw invalid("Unsupported slot override status");
		};
	}

	private OccupancySourceType activeSourceType(FieldSlotOverride override) {
		if (override.isDeleted()) {
			return null;
		}
		return switch (override.getAvailabilityStatus()) {
			case BLOCKED, MAINTENANCE -> OccupancySourceType.OWNER_BLOCK;
			case CLOSED -> OccupancySourceType.CLOSURE;
			default -> null;
		};
	}

	private FieldSlotOverride newOverride(
			Field field,
			UpsertFieldSlotOverrideRequest request,
			FieldSlotTemplate template) {
		return FieldSlotOverride.create(
				field, request.specificDate(), request.scope(), template,
				request.availabilityStatus(), request.overridePrice(),
				normalizeReason(request.reason()));
	}

	private void applyUpdate(
			FieldSlotOverride override,
			UpsertFieldSlotOverrideRequest request,
			FieldSlotTemplate template) {
		override.update(
				request.specificDate(), request.scope(), template,
				request.availabilityStatus(), request.overridePrice(),
				normalizeReason(request.reason()));
	}

	private void ensureUnique(
			Long fieldId,
			Long excludedOverrideId,
			UpsertFieldSlotOverrideRequest request) {
		boolean duplicate = overrideRepository
				.findAllByFieldIdAndSpecificDateAndDeletedAtIsNullOrderByIdAsc(
						fieldId, request.specificDate())
				.stream()
				.filter(existing -> !existing.getId().equals(excludedOverrideId))
				.anyMatch(existing -> existing.getScope() == request.scope()
						&& (request.scope() == SlotOverrideScope.FULL_DAY
								|| existing.getSlotTemplate().getId()
										.equals(request.slotTemplateId())));
		if (duplicate) {
			throw new BusinessException(
					"INVALID_SLOT_OVERRIDE",
					"An override already exists for the requested date and scope",
					HttpStatus.CONFLICT);
		}
	}

	private Field requireOwnedField(Long fieldId) {
		return fieldRepository.findByIdAndStadiumOwnerId(
				fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private Field requireOwnedFieldForUpdate(Long fieldId, Long ownerId) {
		return fieldRepository.findOwnedByIdForUpdate(fieldId, ownerId)
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private FieldSlotOverride requireOwnedOverride(
			Long fieldId,
			Long overrideId,
			Long ownerId) {
		return overrideRepository.findOwnedById(overrideId, fieldId, ownerId)
				.orElseThrow(() -> new ResourceNotFoundException("Slot override not found"));
	}

	private FieldSlotOverride requireOwnedOverrideForUpdate(
			Long fieldId,
			Long overrideId,
			Long ownerId) {
		return overrideRepository.findOwnedByIdForUpdate(overrideId, fieldId, ownerId)
				.orElseThrow(() -> new ResourceNotFoundException("Slot override not found"));
	}

	private void requireNotDeleted(FieldSlotOverride override) {
		if (override.isDeleted()) {
			throw new ResourceNotFoundException("Slot override not found");
		}
	}

	private OccupancyReference requireOccupancy(FieldSlotOverride override) {
		return Optional.ofNullable(override.getOccupancyReference())
				.orElseThrow(() -> new IllegalStateException(
						"Active slot override has no canonical occupancy"));
	}

	private String normalizeReason(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim().replaceAll("\\s+", " ");
	}

	private String releaseReason(String requestedReason, String fallback) {
		String normalized = normalizeReason(requestedReason);
		return normalized == null ? fallback : normalized;
	}

	private BusinessException invalid(String message) {
		return new BusinessException("INVALID_SLOT_OVERRIDE", message, HttpStatus.BAD_REQUEST);
	}

	private BusinessException changed() {
		return new BusinessException(
				"SLOT_OVERRIDE_CHANGED",
				"The slot override changed before the command could be applied",
				HttpStatus.CONFLICT);
	}

	private RuntimeException mapStale(OccupancyCommandExecutionException exception) {
		return exception.getKind() == OccupancyFailureKind.STALE_COMMAND
				? changed()
				: exception;
	}

	private <T> T requireResult(T result) {
		return Objects.requireNonNull(result, "slot override transaction result");
	}

	private record OverrideTarget(
			OccupancySourceType sourceType,
			FieldSlotTemplate template,
			OccupancyClaim claim) {
	}

	private final class CreateReserveWork
			implements ReserveOccupancyWork<FieldSlotOverrideResponse> {
		private final Long fieldId;
		private final Long ownerId;
		private final UpsertFieldSlotOverrideRequest request;
		private FieldSlotOverride override;
		private OverrideTarget target;
		private FieldSlotOverrideResponse result;

		private CreateReserveWork(Long fieldId, Long ownerId, UpsertFieldSlotOverrideRequest request) {
			this.fieldId = fieldId;
			this.ownerId = ownerId;
			this.request = request;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(new OccupancyKey(fieldId, request.specificDate()));
		}

		@Override
		public void lockAndReread() {
			Field field = requireOwnedFieldForUpdate(fieldId, ownerId);
			target = resolveTarget(fieldId, request);
			ensureUnique(fieldId, null, request);
			override = overrideRepository.saveAndFlush(newOverride(field, request, target.template()));
		}

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			return OccupancySourceAggregate.override(override.getId());
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.empty();
		}

		@Override
		public OccupancyClaim authoritativeClaim() {
			return Objects.requireNonNull(target.claim(), "active override claim");
		}

		@Override
		public void apply(OccupancyReference occupancyReference) {
			override.attachOccupancy(occupancyReference);
			result = FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(override));
		}

		@Override
		public FieldSlotOverrideResponse result() {
			return result;
		}
	}

	private final class ExistingReserveWork
			implements ReserveOccupancyWork<FieldSlotOverrideResponse> {
		private final Long fieldId;
		private final Long overrideId;
		private final Long ownerId;
		private final UpsertFieldSlotOverrideRequest request;
		private FieldSlotOverride override;
		private OverrideTarget target;
		private UUID expectedCurrentId;
		private FieldSlotOverrideResponse result;

		private ExistingReserveWork(
				Long fieldId, Long overrideId, Long ownerId, UpsertFieldSlotOverrideRequest request) {
			this.fieldId = fieldId;
			this.overrideId = overrideId;
			this.ownerId = ownerId;
			this.request = request;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(new OccupancyKey(fieldId, request.specificDate()));
		}

		@Override
		public void lockAndReread() {
			override = requireOwnedOverrideForUpdate(fieldId, overrideId, ownerId);
			requireNotDeleted(override);
			if (activeSourceType(override) != null) {
				throw changed();
			}
			target = resolveTarget(fieldId, request);
			ensureUnique(fieldId, overrideId, request);
			expectedCurrentId = Optional.ofNullable(override.getOccupancyReference())
					.map(OccupancyReference::getOccupancyId)
					.orElse(null);
		}

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			return OccupancySourceAggregate.override(overrideId);
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(expectedCurrentId);
		}

		@Override
		public OccupancyClaim authoritativeClaim() {
			return Objects.requireNonNull(target.claim(), "active override claim");
		}

		@Override
		public void apply(OccupancyReference occupancyReference) {
			applyUpdate(override, request, target.template());
			if (expectedCurrentId == null) {
				override.attachOccupancy(occupancyReference);
			}
			else {
				override.reactivateOccupancy(expectedCurrentId, occupancyReference);
			}
			result = FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(override));
		}

		@Override
		public FieldSlotOverrideResponse result() {
			return result;
		}
	}

	private final class UpdateReplaceWork
			implements ReplaceOccupancyWork<FieldSlotOverrideResponse> {
		private final Long fieldId;
		private final Long overrideId;
		private final Long ownerId;
		private final UpsertFieldSlotOverrideRequest request;
		private FieldSlotOverride override;
		private OverrideTarget target;
		private UUID currentOccupancyId;
		private FieldSlotOverrideResponse result;

		private UpdateReplaceWork(
				Long fieldId, Long overrideId, Long ownerId, UpsertFieldSlotOverrideRequest request) {
			this.fieldId = fieldId;
			this.overrideId = overrideId;
			this.ownerId = ownerId;
			this.request = request;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(new OccupancyKey(fieldId, request.specificDate()));
		}

		@Override
		public void lockAndReread() {
			override = requireOwnedOverrideForUpdate(fieldId, overrideId, ownerId);
			requireNotDeleted(override);
			target = resolveTarget(fieldId, request);
			ensureUnique(fieldId, overrideId, request);
			currentOccupancyId = requireOccupancy(override).getOccupancyId();
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.of(currentOccupancyId);
		}

		@Override
		public OccupancyClaim authoritativeReplacement() {
			return Objects.requireNonNull(target.claim(), "active override claim");
		}

		@Override
		public void apply(OccupancyReference expected, OccupancyReference replacement) {
			applyUpdate(override, request, target.template());
			override.replaceOccupancy(expected.getOccupancyId(), replacement);
			result = FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(override));
		}

		@Override
		public FieldSlotOverrideResponse result() {
			return result;
		}
	}

	private final class UpdateReleaseWork
			implements ReleaseOccupancyWork<FieldSlotOverrideResponse> {
		private final Long fieldId;
		private final Long overrideId;
		private final Long ownerId;
		private final UpsertFieldSlotOverrideRequest request;
		private FieldSlotOverride override;
		private FieldSlotTemplate targetTemplate;
		private UUID currentOccupancyId;
		private FieldSlotOverrideResponse result;

		private UpdateReleaseWork(
				Long fieldId, Long overrideId, Long ownerId, UpsertFieldSlotOverrideRequest request) {
			this.fieldId = fieldId;
			this.overrideId = overrideId;
			this.ownerId = ownerId;
			this.request = request;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(new OccupancyKey(fieldId, request.specificDate()));
		}

		@Override
		public void lockAndReread() {
			override = requireOwnedOverrideForUpdate(fieldId, overrideId, ownerId);
			requireNotDeleted(override);
			OverrideTarget target = resolveTarget(fieldId, request);
			if (target.sourceType() != null) {
				throw changed();
			}
			targetTemplate = target.template();
			ensureUnique(fieldId, overrideId, request);
			currentOccupancyId = requireOccupancy(override).getOccupancyId();
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.of(currentOccupancyId);
		}

		@Override
		public void apply(OccupancyReference occupancyReference) {
			applyUpdate(override, request, targetTemplate);
			result = FieldSlotOverrideResponse.from(overrideRepository.saveAndFlush(override));
		}

		@Override
		public FieldSlotOverrideResponse result() {
			return result;
		}
	}

	private final class DeleteReleaseWork implements ReleaseOccupancyWork<Boolean> {
		private final Long fieldId;
		private final Long overrideId;
		private final Long ownerId;
		private FieldSlotOverride override;
		private UUID currentOccupancyId;

		private DeleteReleaseWork(Long fieldId, Long overrideId, Long ownerId) {
			this.fieldId = fieldId;
			this.overrideId = overrideId;
			this.ownerId = ownerId;
		}

		@Override
		public void lockAndReread() {
			override = requireOwnedOverrideForUpdate(fieldId, overrideId, ownerId);
			currentOccupancyId = requireOccupancy(override).getOccupancyId();
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.of(currentOccupancyId);
		}

		@Override
		public void apply(OccupancyReference occupancyReference) {
			override.retire(clock.instant());
			overrideRepository.saveAndFlush(override);
		}

		@Override
		public Boolean result() {
			return Boolean.TRUE;
		}
	}
}
