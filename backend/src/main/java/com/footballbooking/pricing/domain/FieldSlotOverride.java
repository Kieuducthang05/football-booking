package com.footballbooking.pricing.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.footballbooking.field.domain.Field;
import com.footballbooking.occupancy.domain.OccupancyReference;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "field_slot_overrides")
public class FieldSlotOverride {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "field_id", nullable = false)
	private Field field;

	@Column(name = "specific_date", nullable = false)
	private LocalDate specificDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "override_scope", nullable = false, length = 20)
	private SlotOverrideScope scope;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "slot_template_id")
	private FieldSlotTemplate slotTemplate;

	@Embedded
	private OccupancyReference occupancyReference;

	@Enumerated(EnumType.STRING)
	@Column(name = "availability_status", nullable = false, length = 20)
	private SlotAvailabilityStatus availabilityStatus;

	@Column(name = "override_price", precision = 14, scale = 2)
	private BigDecimal overridePrice;

	@Column(length = 500)
	private String reason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected FieldSlotOverride() {
	}

	private FieldSlotOverride(
			Field field,
			LocalDate specificDate,
			SlotOverrideScope scope,
			FieldSlotTemplate slotTemplate,
			SlotAvailabilityStatus availabilityStatus,
			BigDecimal overridePrice,
			String reason) {
		this.field = field;
		update(specificDate, scope, slotTemplate, availabilityStatus, overridePrice, reason);
	}

	public static FieldSlotOverride create(
			Field field,
			LocalDate specificDate,
			SlotOverrideScope scope,
			FieldSlotTemplate slotTemplate,
			SlotAvailabilityStatus availabilityStatus,
			BigDecimal overridePrice,
			String reason) {
		return new FieldSlotOverride(
				field,
				specificDate,
				scope,
				slotTemplate,
				availabilityStatus,
				overridePrice,
				reason);
	}

	public void update(
			LocalDate specificDate,
			SlotOverrideScope scope,
			FieldSlotTemplate slotTemplate,
			SlotAvailabilityStatus availabilityStatus,
			BigDecimal overridePrice,
			String reason) {
		if (deletedAt != null) {
			throw new IllegalStateException("Retired slot override cannot be updated");
		}
		this.specificDate = specificDate;
		this.scope = scope;
		this.slotTemplate = slotTemplate;
		this.availabilityStatus = availabilityStatus;
		this.overridePrice = overridePrice;
		this.reason = reason;
	}

	@PrePersist
	void prePersist() {
		Instant now = Instant.now();
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void preUpdate() {
		updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Field getField() {
		return field;
	}

	public LocalDate getSpecificDate() {
		return specificDate;
	}

	public SlotOverrideScope getScope() {
		return scope;
	}

	public FieldSlotTemplate getSlotTemplate() {
		return slotTemplate;
	}

	public OccupancyReference getOccupancyReference() {
		return occupancyReference;
	}

	public void attachOccupancy(OccupancyReference occupancyReference) {
		requireActive();
		if (this.occupancyReference != null) {
			throw new IllegalStateException("Slot override already has an occupancy claim");
		}
		if (occupancyReference == null
				|| !occupancyReference.getSourceType().isOverrideSource()) {
			throw new IllegalArgumentException("Slot override requires an override occupancy source");
		}
		this.occupancyReference = occupancyReference;
	}

	public void reactivateOccupancy(
			UUID expectedOccupancyId,
			OccupancyReference replacement) {
		requireActive();
		if (occupancyReference == null
				|| !occupancyReference.getOccupancyId().equals(expectedOccupancyId)) {
			throw new IllegalStateException(
					"Slot override no longer references the expected occupancy claim");
		}
		if (replacement == null || !replacement.getSourceType().isOverrideSource()) {
			throw new IllegalArgumentException(
					"Slot override requires an override occupancy source");
		}
		if (!occupancyReference.getSourceId().equals(replacement.getSourceId())) {
			throw new IllegalArgumentException(
					"Slot override reactivation must preserve source identity");
		}
		this.occupancyReference = replacement;
	}

	public void replaceOccupancy(
			UUID expectedOccupancyId,
			OccupancyReference replacement) {
		requireActive();
		if (occupancyReference == null
				|| !occupancyReference.getOccupancyId().equals(expectedOccupancyId)) {
			throw new IllegalStateException(
					"Slot override no longer references the expected occupancy claim");
		}
		if (replacement == null || !replacement.getSourceType().isOverrideSource()) {
			throw new IllegalArgumentException(
					"Slot override requires an override occupancy source");
		}
		if (!occupancyReference.getSourceId().equals(replacement.getSourceId())) {
			throw new IllegalArgumentException(
					"Slot override replacement must preserve source identity");
		}
		this.occupancyReference = replacement;
	}

	public void retire(Instant deletedAt) {
		if (this.deletedAt != null) {
			return;
		}
		Instant retirementTime = java.util.Objects.requireNonNull(
				deletedAt, "deletedAt");
		if (createdAt != null && retirementTime.isBefore(createdAt)) {
			throw new IllegalArgumentException(
					"Slot override retirement cannot precede creation");
		}
		this.deletedAt = retirementTime;
	}

	private void requireActive() {
		if (deletedAt != null) {
			throw new IllegalStateException("Retired slot override cannot change occupancy");
		}
	}

	public SlotAvailabilityStatus getAvailabilityStatus() {
		return availabilityStatus;
	}

	public BigDecimal getOverridePrice() {
		return overridePrice;
	}

	public String getReason() {
		return reason;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}

	public boolean isDeleted() {
		return deletedAt != null;
	}

	public long getVersion() {
		return version;
	}
}
