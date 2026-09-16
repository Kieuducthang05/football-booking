package com.footballbooking.occupancy.domain;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class FieldOccupancyDayId implements Serializable {

	@Column(name = "field_id", nullable = false)
	private Long fieldId;

	@Column(name = "booking_date", nullable = false)
	private LocalDate bookingDate;

	protected FieldOccupancyDayId() {
	}

	public FieldOccupancyDayId(Long fieldId, LocalDate bookingDate) {
		this.fieldId = Objects.requireNonNull(fieldId, "fieldId");
		this.bookingDate = Objects.requireNonNull(bookingDate, "bookingDate");
	}

	public Long getFieldId() {
		return fieldId;
	}

	public LocalDate getBookingDate() {
		return bookingDate;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof FieldOccupancyDayId that)) {
			return false;
		}
		return fieldId.equals(that.fieldId) && bookingDate.equals(that.bookingDate);
	}

	@Override
	public int hashCode() {
		return Objects.hash(fieldId, bookingDate);
	}
}
