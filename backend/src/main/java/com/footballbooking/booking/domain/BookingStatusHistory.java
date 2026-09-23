package com.footballbooking.booking.domain;

import java.time.Instant;
import java.util.Objects;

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
	@Column(name = "old_status", length = 30)
	private BookingStatus oldStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "new_status", nullable = false, length = 30)
	private BookingStatus newStatus;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "changed_by")
	private User changedBy;

	@Enumerated(EnumType.STRING)
	@Column(name = "actor_type", length = 20)
	private BookingTransitionActor actorType;

	@Enumerated(EnumType.STRING)
	@Column(name = "transition_source", length = 50)
	private BookingTransitionSource source;

	@Column(name = "correlation_id", length = 128)
	private String correlationId;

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
			BookingTransitionActor actorType,
			BookingTransitionSource source,
			String reason,
			String correlationId,
			Instant createdAt) {
		this.booking = Objects.requireNonNull(booking, "booking");
		this.oldStatus = oldStatus;
		this.newStatus = Objects.requireNonNull(newStatus, "newStatus");
		this.changedBy = changedBy;
		this.actorType = Objects.requireNonNull(actorType, "actorType");
		this.source = Objects.requireNonNull(source, "source");
		if (actorType == BookingTransitionActor.SYSTEM && changedBy != null) {
			throw new IllegalArgumentException("SYSTEM history must not claim a user actor");
		}
		if (actorType != BookingTransitionActor.SYSTEM && changedBy == null) {
			throw new IllegalArgumentException("User history requires changedBy");
		}
		this.reason = requireText(reason, "reason", 1000);
		this.correlationId = requireText(correlationId, "correlationId", 128);
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
	}

	public static BookingStatusHistory record(
			Booking booking,
			BookingStatus oldStatus,
			BookingStatus newStatus,
			User changedBy,
			BookingTransitionActor actorType,
			BookingTransitionSource source,
			String reason,
			String correlationId,
			Instant createdAt) {
		return new BookingStatusHistory(
				booking,
				oldStatus,
				newStatus,
				changedBy,
				actorType,
				source,
				reason,
				correlationId,
				java.util.Objects.requireNonNull(createdAt, "createdAt"));
	}

	public static BookingStatusHistory initialState(
			Booking booking,
			BookingStatus initialStatus,
			User actor,
			BookingTransitionActor actorType,
			BookingTransitionSource source,
			String reason,
			String correlationId,
			Instant createdAt) {
		return record(
				booking,
				null,
				initialStatus,
				actor,
				actorType,
				source,
				reason,
				correlationId,
				createdAt);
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

	public BookingTransitionActor getActorType() {
		return actorType;
	}

	public BookingTransitionSource getSource() {
		return source;
	}

	public String getReason() {
		return reason;
	}

	public String getCorrelationId() {
		return correlationId;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	private static String requireText(String value, String field, int maximumLength) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " is required");
		}
		String normalized = value.trim().replaceAll("\\s+", " ");
		if (normalized.length() > maximumLength) {
			throw new IllegalArgumentException(field + " is too long");
		}
		return normalized;
	}
}
