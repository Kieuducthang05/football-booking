package com.footballbooking.booking.domain;

import java.time.Instant;

import com.footballbooking.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "booking_status_history")
public class BookingStatusHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false)
	private Booking booking;

	@Enumerated(EnumType.STRING)
	@Column(name = "old_status", nullable = false, length = 30)
	private BookingStatus oldStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "new_status", nullable = false, length = 30)
	private BookingStatus newStatus;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "changed_by", nullable = false)
	private User changedBy;

	@Column(length = 1000)
	private String reason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected BookingStatusHistory() {
	}

	private BookingStatusHistory(
			Booking booking,
			BookingStatus oldStatus,
			BookingStatus newStatus,
			User changedBy,
			String reason,
			Instant createdAt) {
		this.booking = booking;
		this.oldStatus = oldStatus;
		this.newStatus = newStatus;
		this.changedBy = changedBy;
		this.reason = reason;
		this.createdAt = createdAt;
	}

	public static BookingStatusHistory record(
			Booking booking,
			BookingStatus oldStatus,
			BookingStatus newStatus,
			User changedBy,
			String reason,
			Instant createdAt) {
		return new BookingStatusHistory(
				booking,
				oldStatus,
				newStatus,
				changedBy,
				reason,
				java.util.Objects.requireNonNull(createdAt, "createdAt"));
	}

	public Long getId() {
		return id;
	}

	public Booking getBooking() {
		return booking;
	}

	public BookingStatus getOldStatus() {
		return oldStatus;
	}

	public BookingStatus getNewStatus() {
		return newStatus;
	}

	public User getChangedBy() {
		return changedBy;
	}

	public String getReason() {
		return reason;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
