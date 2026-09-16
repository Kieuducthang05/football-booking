package com.footballbooking.occupancy.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.footballbooking.field.domain.Field;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "field_slot_occupancies")
public class FieldSlotOccupancy {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "field_id", nullable = false)
	private Field field;

	@Column(name = "booking_date", nullable = false)
	private LocalDate bookingDate;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "slot_plan_id")
	private FieldSlotPlan slotPlan;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "slot_template_id")
	private FieldSlotTemplate slotTemplate;

	@Column(name = "start_at", nullable = false, updatable = false)
	private Instant startAt;

	@Column(name = "end_at", nullable = false, updatable = false)
	private Instant endAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "source_type", nullable = false, updatable = false, length = 30)
	private OccupancySourceType sourceType;

	@Column(name = "source_id", nullable = false, updatable = false)
	private UUID sourceId;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "created_actor_type", nullable = false, updatable = false, length = 20)
	private OccupancyActorType createdActorType;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "created_by", updatable = false)
	private User createdBy;

	@Column(name = "correlation_id", nullable = false, updatable = false)
	private UUID correlationId;

	@Column(name = "released_at")
	private Instant releasedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "released_actor_type", length = 20)
	private OccupancyActorType releasedActorType;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "released_by")
	private User releasedBy;

	@Column(name = "release_reason", length = 500)
	private String releaseReason;

	@Column(name = "release_correlation_id")
	private UUID releaseCorrelationId;

	@Version
	@Column(nullable = false)
	private long version;

	protected FieldSlotOccupancy() {
	}

	private FieldSlotOccupancy(
			UUID id,
			Field field,
			LocalDate bookingDate,
			FieldSlotPlan slotPlan,
			FieldSlotTemplate slotTemplate,
			Instant startAt,
			Instant endAt,
			OccupancySourceType sourceType,
			UUID sourceId,
			Instant createdAt,
			OccupancyActorType createdActorType,
			User createdBy,
			UUID correlationId) {
		this.id = Objects.requireNonNull(id, "id");
		this.field = Objects.requireNonNull(field, "field");
		this.bookingDate = Objects.requireNonNull(bookingDate, "bookingDate");
		this.slotPlan = slotPlan;
		this.slotTemplate = slotTemplate;
		this.startAt = Objects.requireNonNull(startAt, "startAt");
		this.endAt = Objects.requireNonNull(endAt, "endAt");
		this.sourceType = Objects.requireNonNull(sourceType, "sourceType");
		this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
		this.createdActorType = Objects.requireNonNull(createdActorType, "createdActorType");
		this.createdBy = createdBy;
		this.correlationId = Objects.requireNonNull(correlationId, "correlationId");
		validateCreationShape();
	}

	public static FieldSlotOccupancy fixedSlot(
			UUID id,
			Field field,
			LocalDate bookingDate,
			FieldSlotPlan slotPlan,
			FieldSlotTemplate slotTemplate,
			Instant startAt,
			Instant endAt,
			OccupancySourceType sourceType,
			UUID sourceId,
			Instant createdAt,
			OccupancyActorType createdActorType,
			User createdBy,
			UUID correlationId) {
		return new FieldSlotOccupancy(
				id, field, bookingDate, slotPlan, slotTemplate, startAt, endAt,
				sourceType, sourceId, createdAt, createdActorType, createdBy, correlationId);
	}

	public static FieldSlotOccupancy protectiveRange(
			UUID id,
			Field field,
			LocalDate bookingDate,
			Instant startAt,
			Instant endAt,
			OccupancySourceType sourceType,
			UUID sourceId,
			Instant createdAt,
			OccupancyActorType createdActorType,
			User createdBy,
			UUID correlationId) {
		if (!sourceType.allowsRangeWithoutTemplate()) {
			throw new IllegalArgumentException("Occupancy source requires a fixed slot");
		}
		return new FieldSlotOccupancy(
				id, field, bookingDate, null, null, startAt, endAt,
				sourceType, sourceId, createdAt, createdActorType, createdBy, correlationId);
	}

	@PrePersist
	void prePersist() {
		validateCreationShape();
	}

	private void validateCreationShape() {
		if (!startAt.isBefore(endAt)) {
			throw new IllegalArgumentException("Occupancy startAt must be before endAt");
		}
		if ((slotPlan == null) != (slotTemplate == null)) {
			throw new IllegalArgumentException("Occupancy plan and template must be supplied together");
		}
		if (sourceType.requiresFixedSlot() && slotTemplate == null) {
			throw new IllegalArgumentException("Occupancy source requires a fixed slot");
		}
		if (sourceType == OccupancySourceType.LEGACY_QUARANTINE && slotTemplate != null) {
			throw new IllegalArgumentException("Legacy quarantine must use a protective range");
		}
		if ((createdActorType == OccupancyActorType.USER) != (createdBy != null)) {
			throw new IllegalArgumentException("User occupancy actor requires a user reference");
		}
	}

	public void release(
			Instant releasedAt,
			OccupancyActorType actorType,
			User actor,
			String reason,
			UUID correlationId) {
		if (this.releasedAt != null) {
			throw new IllegalStateException("Released occupancy cannot be released again");
		}
		if (releasedAt.isBefore(createdAt)) {
			throw new IllegalArgumentException("Occupancy release cannot precede creation");
		}
		if ((actorType == OccupancyActorType.USER) != (actor != null)) {
			throw new IllegalArgumentException("User occupancy actor requires a user reference");
		}
		if (reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("Occupancy release reason is mandatory");
		}
		this.releasedAt = releasedAt;
		this.releasedActorType = actorType;
		this.releasedBy = actor;
		this.releaseReason = reason.trim();
		this.releaseCorrelationId = Objects.requireNonNull(correlationId, "correlationId");
	}

	public UUID getId() { return id; }
	public Field getField() { return field; }
	public LocalDate getBookingDate() { return bookingDate; }
	public FieldSlotPlan getSlotPlan() { return slotPlan; }
	public FieldSlotTemplate getSlotTemplate() { return slotTemplate; }
	public Instant getStartAt() { return startAt; }
	public Instant getEndAt() { return endAt; }
	public OccupancySourceType getSourceType() { return sourceType; }
	public UUID getSourceId() { return sourceId; }
	public Instant getCreatedAt() { return createdAt; }
	public OccupancyActorType getCreatedActorType() { return createdActorType; }
	public User getCreatedBy() { return createdBy; }
	public UUID getCorrelationId() { return correlationId; }
	public Instant getReleasedAt() { return releasedAt; }
	public OccupancyActorType getReleasedActorType() { return releasedActorType; }
	public User getReleasedBy() { return releasedBy; }
	public String getReleaseReason() { return releaseReason; }
	public UUID getReleaseCorrelationId() { return releaseCorrelationId; }
	public long getVersion() { return version; }
	public boolean isActive() { return releasedAt == null; }
}
