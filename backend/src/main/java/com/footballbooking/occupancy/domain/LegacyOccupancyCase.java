package com.footballbooking.occupancy.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.footballbooking.field.domain.Field;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "legacy_occupancy_cases")
public class LegacyOccupancyCase {

	@Id
	private UUID id;

	@Column(name = "occupancy_id", nullable = false, unique = true, updatable = false)
	private UUID occupancyId;

	@Enumerated(EnumType.STRING)
	@Column(name = "source_type", nullable = false, updatable = false, length = 30)
	private OccupancySourceType sourceType;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "field_id", nullable = false)
	private Field field;

	@Column(name = "booking_date", nullable = false)
	private LocalDate bookingDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "case_kind", nullable = false, length = 30)
	private LegacyOccupancyCaseKind caseKind;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private LegacyOccupancyCaseStatus status;

	@Column(name = "review_reference", nullable = false, unique = true, length = 120)
	private String reviewReference;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	@Column(name = "resolution_reason", length = 500)
	private String resolutionReason;

	protected LegacyOccupancyCase() {
	}

	public UUID getId() { return id; }
	public UUID getOccupancyId() { return occupancyId; }
	public OccupancySourceType getSourceType() { return sourceType; }
	public Field getField() { return field; }
	public LocalDate getBookingDate() { return bookingDate; }
	public LegacyOccupancyCaseKind getCaseKind() { return caseKind; }
	public LegacyOccupancyCaseStatus getStatus() { return status; }
	public String getReviewReference() { return reviewReference; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getResolvedAt() { return resolvedAt; }
	public String getResolutionReason() { return resolutionReason; }
}
