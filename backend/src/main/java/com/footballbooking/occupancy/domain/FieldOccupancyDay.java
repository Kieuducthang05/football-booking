package com.footballbooking.occupancy.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "field_occupancy_days")
public class FieldOccupancyDay {

	@EmbeddedId
	private FieldOccupancyDayId id;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected FieldOccupancyDay() {
	}

	public FieldOccupancyDay(FieldOccupancyDayId id, Instant createdAt) {
		this.id = id;
		this.createdAt = createdAt;
	}

	public FieldOccupancyDayId getId() {
		return id;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
