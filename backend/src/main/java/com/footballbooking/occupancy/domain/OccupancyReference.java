package com.footballbooking.occupancy.domain;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class OccupancyReference {

	@Column(name = "occupancy_id")
	private UUID occupancyId;

	@Column(name = "occupancy_source_id")
	private UUID sourceId;

	@Enumerated(EnumType.STRING)
	@Column(name = "occupancy_source_type", length = 30)
	private OccupancySourceType sourceType;

	protected OccupancyReference() {
	}

	private OccupancyReference(
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		this.occupancyId = Objects.requireNonNull(occupancyId, "occupancyId");
		this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
		this.sourceType = Objects.requireNonNull(sourceType, "sourceType");
	}

	public static OccupancyReference booking(
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		if (!sourceType.isBookingSource()) {
			throw new IllegalArgumentException("Occupancy source is not a booking source");
		}
		return new OccupancyReference(occupancyId, sourceId, sourceType);
	}

	public static OccupancyReference override(
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		if (!sourceType.isOverrideSource()) {
			throw new IllegalArgumentException("Occupancy source is not an override source");
		}
		return new OccupancyReference(occupancyId, sourceId, sourceType);
	}

	public UUID getOccupancyId() {
		return occupancyId;
	}

	public UUID getSourceId() {
		return sourceId;
	}

	public OccupancySourceType getSourceType() {
		return sourceType;
	}
}
