package com.footballbooking.occupancy.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "occupancy_source_generations")
public class OccupancySourceGeneration {

	@Id
	@Column(name = "occupancy_id", updatable = false)
	private UUID occupancyId;

	@Column(name = "source_id", nullable = false, updatable = false)
	private UUID sourceId;

	@Enumerated(EnumType.STRING)
	@Column(name = "source_type", nullable = false, updatable = false, length = 30)
	private OccupancySourceType sourceType;

	@Column(name = "generation_number", nullable = false, updatable = false)
	private long generationNumber;

	@Column(name = "booking_id", updatable = false)
	private Long bookingId;

	@Column(name = "field_slot_override_id", updatable = false)
	private Long fieldSlotOverrideId;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected OccupancySourceGeneration() {
	}

	private OccupancySourceGeneration(
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			long generationNumber,
			Long bookingId,
			Long fieldSlotOverrideId,
			Instant createdAt) {
		this.occupancyId = Objects.requireNonNull(occupancyId, "occupancyId");
		this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
		this.sourceType = Objects.requireNonNull(sourceType, "sourceType");
		if (generationNumber < 1) {
			throw new IllegalArgumentException("Occupancy generation number must be positive");
		}
		this.generationNumber = generationNumber;
		this.bookingId = bookingId;
		this.fieldSlotOverrideId = fieldSlotOverrideId;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
	}

	public static OccupancySourceGeneration create(
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			long generationNumber,
			OccupancySourceAggregate aggregate,
			Instant createdAt) {
		aggregate.requireCompatible(sourceType);
		return switch (aggregate.kind()) {
			case BOOKING -> new OccupancySourceGeneration(
					occupancyId, sourceId, sourceType, generationNumber,
					aggregate.id(), null, createdAt);
			case FIELD_SLOT_OVERRIDE -> new OccupancySourceGeneration(
					occupancyId, sourceId, sourceType, generationNumber,
					null, aggregate.id(), createdAt);
		};
	}

	public UUID getOccupancyId() { return occupancyId; }
	public UUID getSourceId() { return sourceId; }
	public OccupancySourceType getSourceType() { return sourceType; }
	public long getGenerationNumber() { return generationNumber; }
	public Long getBookingId() { return bookingId; }
	public Long getFieldSlotOverrideId() { return fieldSlotOverrideId; }
	public Instant getCreatedAt() { return createdAt; }

	public boolean belongsTo(OccupancySourceAggregate aggregate) {
		return switch (aggregate.kind()) {
			case BOOKING -> Objects.equals(bookingId, aggregate.id())
					&& fieldSlotOverrideId == null;
			case FIELD_SLOT_OVERRIDE -> bookingId == null
					&& Objects.equals(fieldSlotOverrideId, aggregate.id());
		};
	}
}
