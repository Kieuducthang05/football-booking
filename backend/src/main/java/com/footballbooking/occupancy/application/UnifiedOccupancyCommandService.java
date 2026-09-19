package com.footballbooking.occupancy.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.occupancy.domain.FieldOccupancyDayId;
import com.footballbooking.occupancy.domain.FieldSlotOccupancy;
import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceGeneration;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.occupancy.infrastructure.FieldOccupancyDayRepository;
import com.footballbooking.occupancy.infrastructure.FieldSlotOccupancyRepository;
import com.footballbooking.occupancy.infrastructure.OccupancyConstraintViolationTranslator;
import com.footballbooking.occupancy.infrastructure.OccupancyDatabaseFailureClassifier;
import com.footballbooking.occupancy.infrastructure.OccupancyScopeProjection;
import com.footballbooking.occupancy.infrastructure.OccupancySourceGenerationRepository;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.user.domain.User;

import jakarta.persistence.EntityManager;

@Service
public class UnifiedOccupancyCommandService {

	private final FieldOccupancyDayRepository dayRepository;
	private final FieldSlotOccupancyRepository occupancyRepository;
	private final OccupancySourceGenerationRepository generationRepository;
	private final EntityManager entityManager;
	private final Clock clock;
	private final TransactionTemplate transactionTemplate;

	public UnifiedOccupancyCommandService(
			FieldOccupancyDayRepository dayRepository,
			FieldSlotOccupancyRepository occupancyRepository,
			OccupancySourceGenerationRepository generationRepository,
			EntityManager entityManager,
			Clock clock,
			PlatformTransactionManager transactionManager) {
		this.dayRepository = dayRepository;
		this.occupancyRepository = occupancyRepository;
		this.generationRepository = generationRepository;
		this.entityManager = entityManager;
		this.clock = clock;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.transactionTemplate.setPropagationBehavior(
				TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	public <R> OccupancyCommandResult<R> reserve(
			ReserveOccupancyCommand command,
			ReserveOccupancyWork<R> work) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(work, "work");
		return execute(() -> reserveInTransaction(command, work));
	}

	public <R> OccupancyCommandResult<R> release(
			ReleaseOccupancyCommand command,
			ReleaseOccupancyWork<R> work) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(work, "work");
		OccupancyKey existingKey = preReadKey(command.occupancyId());
		List<OccupancyKey> requestedKeys = new ArrayList<>(work.lockKeys());
		requestedKeys.add(existingKey);
		return execute(() -> releaseInTransaction(command, work, requestedKeys));
	}

	public <R> OccupancyCommandResult<R> replace(
			ReplaceOccupancyCommand command,
			ReplaceOccupancyWork<R> work) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(work, "work");
		OccupancyKey existingKey = preReadKey(command.expectedOccupancyId());
		List<OccupancyKey> requestedKeys = new ArrayList<>(work.lockKeys());
		requestedKeys.add(existingKey);
		return execute(() -> replaceInTransaction(command, work, requestedKeys));
	}

	public static List<OccupancyKey> sortedKeys(Collection<OccupancyKey> keys) {
		if (keys == null || keys.isEmpty()) {
			throw new IllegalArgumentException("At least one occupancy day key is required");
		}
		Set<OccupancyKey> distinct = new LinkedHashSet<>();
		for (OccupancyKey key : keys) {
			distinct.add(Objects.requireNonNull(key, "occupancy key"));
		}
		return distinct.stream().sorted().toList();
	}

	private <R> OccupancyCommandResult<R> reserveInTransaction(
			ReserveOccupancyCommand command,
			ReserveOccupancyWork<R> work) {
		List<OccupancyKey> lockedKeys = lockDays(work.lockKeys());
		work.lockAndReread();
		OccupancySourceAggregate aggregate = Objects.requireNonNull(
				work.sourceAggregate(), "reserve source aggregate");
		aggregate.requireCompatible(command.sourceType());

		Optional<FieldSlotOccupancy> replayCandidate = occupancyRepository
				.findBySourceTypeAndSourceIdAndCorrelationId(
						command.sourceType(), command.sourceId(), command.correlationId());
		List<UUID> occupancyIds = new ArrayList<>();
		replayCandidate.map(FieldSlotOccupancy::getId).ifPresent(occupancyIds::add);
		work.currentOccupancyId().ifPresent(occupancyIds::add);
		List<FieldSlotOccupancy> lockedOccupancies = lockOccupancies(occupancyIds);

		FieldSlotOccupancy replay = findLocked(
				lockedOccupancies,
				replayCandidate.map(FieldSlotOccupancy::getId).orElse(null));
		if (replay != null) {
			validateReplay(command, work.authoritativeClaim(), replay);
			validateGeneration(aggregate, replay);
			return result(replay.getId(), OccupancyCommandOutcome.REPLAYED, work.result());
		}

		FieldSlotOccupancy current = findLocked(
				lockedOccupancies,
				work.currentOccupancyId().orElse(null));
		if (current != null) {
			validateSource(
					current, command.sourceId(), current.getSourceType(), aggregate);
			if (current.isActive()) {
				throw stale("Occupancy source already has an active current generation");
			}
		}

		OccupancyClaim claim = work.authoritativeClaim();
		requireLocked(claim.key(), lockedKeys);
		FieldSlotOccupancy occupancy = createOccupancy(
				command.occupancyId(), command.sourceId(), command.sourceType(),
				claim, command.actorType(), command.actorId(), command.correlationId());
		persistGeneration(occupancy, aggregate);
		work.apply(reference(aggregate, occupancy));
		occupancyRepository.flush();
		return result(occupancy.getId(), OccupancyCommandOutcome.APPLIED, work.result());
	}

	private <R> OccupancyCommandResult<R> releaseInTransaction(
			ReleaseOccupancyCommand command,
			ReleaseOccupancyWork<R> work,
			Collection<OccupancyKey> requestedKeys) {
		lockDays(requestedKeys);
		work.lockAndReread();
		FieldSlotOccupancy occupancy = occupancyRepository
				.findByIdForUpdate(command.occupancyId())
				.orElseThrow(() -> stale("Expected occupancy no longer exists"));
		validateSource(
				occupancy, command.sourceId(), command.sourceType(), command.sourceAggregate());
		validateGeneration(command.sourceAggregate(), occupancy);

		if (!occupancy.isActive()) {
			if (command.correlationId().equals(occupancy.getReleaseCorrelationId())) {
				return result(
						occupancy.getId(), OccupancyCommandOutcome.REPLAYED, work.result());
			}
			throw stale("Occupancy was already released by a different command");
		}
		requireCurrent(work.currentOccupancyId(), occupancy.getId());

		OccupancyReference reference = reference(command.sourceAggregate(), occupancy);
		work.apply(reference);
		occupancy.release(
				clock.instant(), actorType(command.actorType()), actor(command.actorType(), command.actorId()),
				command.reason(), command.correlationId());
		occupancyRepository.flush();
		return result(occupancy.getId(), OccupancyCommandOutcome.APPLIED, work.result());
	}

	private <R> OccupancyCommandResult<R> replaceInTransaction(
			ReplaceOccupancyCommand command,
			ReplaceOccupancyWork<R> work,
			Collection<OccupancyKey> requestedKeys) {
		List<OccupancyKey> lockedKeys = lockDays(requestedKeys);
		work.lockAndReread();

		Optional<FieldSlotOccupancy> replayCandidate = occupancyRepository
				.findBySourceTypeAndSourceIdAndCorrelationId(
						command.replacementSourceType(), command.sourceId(), command.correlationId());
		List<UUID> ids = new ArrayList<>();
		ids.add(command.expectedOccupancyId());
		replayCandidate.map(FieldSlotOccupancy::getId).ifPresent(ids::add);
		List<FieldSlotOccupancy> locked = lockOccupancies(ids);
		FieldSlotOccupancy expected = findLocked(locked, command.expectedOccupancyId());
		if (expected == null) {
			throw stale("Expected occupancy no longer exists");
		}
		validateSource(
				expected, command.sourceId(), command.expectedSourceType(),
				command.sourceAggregate());
		validateGeneration(command.sourceAggregate(), expected);

		FieldSlotOccupancy replay = findLocked(
				locked,
				replayCandidate.map(FieldSlotOccupancy::getId).orElse(null));
		if (replay != null) {
			validateReplay(
					command.replacementOccupancyId(), command.sourceId(),
					command.replacementSourceType(), command.correlationId(),
					work.authoritativeReplacement(), replay);
			validateGeneration(command.sourceAggregate(), replay);
			if (!command.correlationId().equals(expected.getReleaseCorrelationId())) {
				throw stale("Replacement replay does not match the old release command");
			}
			return result(replay.getId(), OccupancyCommandOutcome.REPLAYED, work.result());
		}

		requireCurrent(work.currentOccupancyId(), expected.getId());
		if (!expected.isActive()) {
			throw stale("Expected occupancy is no longer active");
		}
		OccupancyClaim replacementClaim = work.authoritativeReplacement();
		requireLocked(replacementClaim.key(), lockedKeys);

		Instant changedAt = clock.instant();
		expected.release(
				changedAt, actorType(command.actorType()), actor(command.actorType(), command.actorId()),
				command.releaseReason(), command.correlationId());
		occupancyRepository.flush();

		FieldSlotOccupancy replacement = createOccupancy(
				command.replacementOccupancyId(), command.sourceId(),
				command.replacementSourceType(), replacementClaim,
				command.actorType(), command.actorId(), command.correlationId());
		persistGeneration(replacement, command.sourceAggregate());
		work.apply(
				reference(command.sourceAggregate(), expected),
				reference(command.sourceAggregate(), replacement));
		occupancyRepository.flush();
		return result(replacement.getId(), OccupancyCommandOutcome.APPLIED, work.result());
	}

	private List<OccupancyKey> lockDays(Collection<OccupancyKey> keys) {
		List<OccupancyKey> sorted = sortedKeys(keys);
		Instant createdAt = clock.instant();
		for (OccupancyKey key : sorted) {
			dayRepository.insertIfAbsent(key.fieldId(), key.bookingDate(), createdAt);
		}
		dayRepository.flush();
		for (OccupancyKey key : sorted) {
			dayRepository.findByIdForUpdate(
					new FieldOccupancyDayId(key.fieldId(), key.bookingDate()))
					.orElseThrow(() -> new IllegalStateException(
							"Occupancy day guard disappeared after upsert"));
		}
		return sorted;
	}

	private List<FieldSlotOccupancy> lockOccupancies(Collection<UUID> occupancyIds) {
		List<UUID> sorted = occupancyIds.stream()
				.filter(Objects::nonNull)
				.distinct()
				.sorted(Comparator.comparing(UUID::toString))
				.toList();
		return sorted.isEmpty() ? List.of() : occupancyRepository.findAllByIdForUpdate(sorted);
	}

	private FieldSlotOccupancy createOccupancy(
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			OccupancyClaim claim,
			OccupancyActorType actorType,
			Long actorId,
			UUID correlationId) {
		Field field = entityManager.getReference(Field.class, claim.fieldId());
		User actor = actor(actorType, actorId);
		Instant createdAt = clock.instant();
		FieldSlotOccupancy occupancy;
		if (claim.slotTemplateId() == null) {
			occupancy = FieldSlotOccupancy.protectiveRange(
					occupancyId, field, claim.bookingDate(), claim.startAt(), claim.endAt(),
					sourceType, sourceId, createdAt, actorType(actorType), actor, correlationId);
		}
		else {
			FieldSlotPlan plan = entityManager.getReference(
					FieldSlotPlan.class, claim.slotPlanId());
			FieldSlotTemplate template = entityManager.getReference(
					FieldSlotTemplate.class, claim.slotTemplateId());
			occupancy = FieldSlotOccupancy.fixedSlot(
					occupancyId, field, claim.bookingDate(), plan, template,
					claim.startAt(), claim.endAt(), sourceType, sourceId, createdAt,
					actorType(actorType), actor, correlationId);
		}
		return occupancyRepository.save(occupancy);
	}

	private void persistGeneration(
			FieldSlotOccupancy occupancy,
			OccupancySourceAggregate aggregate) {
		long generation = generationRepository.nextGeneration(aggregate);
		generationRepository.save(OccupancySourceGeneration.create(
				occupancy.getId(), occupancy.getSourceId(), occupancy.getSourceType(),
				generation, aggregate, occupancy.getCreatedAt()));
	}

	private void validateReplay(
			ReserveOccupancyCommand command,
			OccupancyClaim claim,
			FieldSlotOccupancy occupancy) {
		validateReplay(
				command.occupancyId(), command.sourceId(), command.sourceType(),
				command.correlationId(), claim, occupancy);
	}

	private void validateReplay(
			UUID expectedId,
			UUID sourceId,
			OccupancySourceType sourceType,
			UUID correlationId,
			OccupancyClaim claim,
			FieldSlotOccupancy occupancy) {
		boolean matches = occupancy.getId().equals(expectedId)
				&& occupancy.getSourceId().equals(sourceId)
				&& occupancy.getSourceType() == sourceType
				&& occupancy.getCorrelationId().equals(correlationId)
				&& occupancy.getField().getId().equals(claim.fieldId())
				&& occupancy.getBookingDate().equals(claim.bookingDate())
				&& Objects.equals(id(occupancy.getSlotPlan()), claim.slotPlanId())
				&& Objects.equals(id(occupancy.getSlotTemplate()), claim.slotTemplateId())
				&& occupancy.getStartAt().equals(claim.startAt())
				&& occupancy.getEndAt().equals(claim.endAt());
		if (!matches) {
			throw stale("Idempotency identity was reused with a different occupancy intent");
		}
	}

	private void validateSource(
			FieldSlotOccupancy occupancy,
			UUID sourceId,
			OccupancySourceType sourceType,
			OccupancySourceAggregate aggregate) {
		if (!occupancy.getSourceId().equals(sourceId)
				|| occupancy.getSourceType() != sourceType) {
			throw stale("Expected occupancy source identity does not match");
		}
		validateGeneration(aggregate, occupancy);
	}

	private void validateGeneration(
			OccupancySourceAggregate aggregate,
			FieldSlotOccupancy occupancy) {
		OccupancySourceGeneration generation = generationRepository
				.findById(occupancy.getId())
				.orElseThrow(() -> stale("Occupancy source generation is missing"));
		if (!generation.belongsTo(aggregate)
				|| !generation.getSourceId().equals(occupancy.getSourceId())
				|| generation.getSourceType() != occupancy.getSourceType()) {
			throw stale("Occupancy generation belongs to a different domain aggregate");
		}
	}

	private OccupancyReference reference(
			OccupancySourceAggregate aggregate,
			FieldSlotOccupancy occupancy) {
		return switch (aggregate.kind()) {
			case BOOKING -> OccupancyReference.booking(
					occupancy.getId(), occupancy.getSourceId(), occupancy.getSourceType());
			case FIELD_SLOT_OVERRIDE -> OccupancyReference.override(
					occupancy.getId(), occupancy.getSourceId(), occupancy.getSourceType());
		};
	}

	private OccupancyKey preReadKey(UUID occupancyId) {
		OccupancyScopeProjection scope = occupancyRepository.findScopeById(occupancyId)
				.orElseThrow(() -> stale("Expected occupancy no longer exists"));
		return new OccupancyKey(scope.getFieldId(), scope.getBookingDate());
	}

	private void requireLocked(OccupancyKey key, List<OccupancyKey> lockedKeys) {
		if (!lockedKeys.contains(key)) {
			throw stale("Authoritative occupancy target changed before locks were acquired");
		}
	}

	private void requireCurrent(Optional<UUID> currentOccupancyId, UUID expectedId) {
		if (currentOccupancyId.isEmpty() || !currentOccupancyId.get().equals(expectedId)) {
			throw stale("Domain aggregate no longer references the expected occupancy");
		}
	}

	private FieldSlotOccupancy findLocked(
			List<FieldSlotOccupancy> occupancies,
			UUID occupancyId) {
		if (occupancyId == null) {
			return null;
		}
		return occupancies.stream()
				.filter(occupancy -> occupancy.getId().equals(occupancyId))
				.findFirst()
				.orElse(null);
	}

	private Long id(FieldSlotPlan plan) {
		return plan == null ? null : plan.getId();
	}

	private Long id(FieldSlotTemplate template) {
		return template == null ? null : template.getId();
	}

	private User actor(OccupancyActorType actorType, Long actorId) {
		return actorType == OccupancyActorType.USER
				? entityManager.getReference(User.class, actorId)
				: null;
	}

	private OccupancyActorType actorType(OccupancyActorType actorType) {
		return actorType;
	}

	private <R> OccupancyCommandResult<R> result(
			UUID occupancyId,
			OccupancyCommandOutcome outcome,
			R domainResult) {
		return new OccupancyCommandResult<>(occupancyId, outcome, domainResult);
	}

	private OccupancyCommandExecutionException stale(String message) {
		return new OccupancyCommandExecutionException(
				OccupancyFailureKind.STALE_COMMAND, message);
	}

	private <T> T execute(Supplier<T> operation) {
		try {
			T result = transactionTemplate.execute(ignored -> operation.get());
			return Objects.requireNonNull(result, "occupancy command result");
		}
		catch (RuntimeException exception) {
			if (exception instanceof BusinessException
					|| exception instanceof OccupancyCommandExecutionException) {
				throw exception;
			}
			if (OccupancyConstraintViolationTranslator.isOccupancyConflict(exception)) {
				throw new BusinessException(
						"SLOT_OCCUPANCY_CONFLICT",
						"The requested field slot is no longer available",
						HttpStatus.CONFLICT);
			}
			Optional<OccupancyFailureKind> failure =
					OccupancyDatabaseFailureClassifier.classify(exception);
			if (failure.isPresent()) {
				throw new OccupancyCommandExecutionException(
						failure.get(),
						failure.get() == OccupancyFailureKind.DEADLOCK
								? "Occupancy command was rolled back after a database deadlock"
								: "Occupancy command was rolled back after a lock timeout",
						exception);
			}
			throw exception;
		}
	}
}
