package com.footballbooking.pricing.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.field.domain.Field;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "field_prices")
public class FieldPrice {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "field_id", nullable = false)
	private Field field;

	@Enumerated(EnumType.STRING)
	@Column(name = "day_of_week", nullable = false, length = 9)
	private DayOfWeek dayOfWeek;

	@Column(name = "start_time", nullable = false)
	private LocalTime startTime;

	@Column(name = "end_time", nullable = false)
	private LocalTime endTime;

	@Column(name = "price_per_hour", nullable = false, precision = 14, scale = 2)
	private BigDecimal pricePerHour;

	@Column(name = "effective_from", nullable = false)
	private LocalDate effectiveFrom;

	@Column(name = "effective_to")
	private LocalDate effectiveTo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private FieldPriceStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected FieldPrice() {
	}

	private FieldPrice(
			Field field,
			DayOfWeek dayOfWeek,
			LocalTime startTime,
			LocalTime endTime,
			BigDecimal pricePerHour,
			LocalDate effectiveFrom,
			LocalDate effectiveTo,
			FieldPriceStatus status) {
		this.field = field;
		update(dayOfWeek, startTime, endTime, pricePerHour, effectiveFrom, effectiveTo, status);
	}

	public static FieldPrice create(
			Field field,
			DayOfWeek dayOfWeek,
			LocalTime startTime,
			LocalTime endTime,
			BigDecimal pricePerHour,
			LocalDate effectiveFrom,
			LocalDate effectiveTo,
			FieldPriceStatus status) {
		return new FieldPrice(
				field,
				dayOfWeek,
				startTime,
				endTime,
				pricePerHour,
				effectiveFrom,
				effectiveTo,
				status);
	}

	public void update(
			DayOfWeek dayOfWeek,
			LocalTime startTime,
			LocalTime endTime,
			BigDecimal pricePerHour,
			LocalDate effectiveFrom,
			LocalDate effectiveTo,
			FieldPriceStatus status) {
		this.dayOfWeek = dayOfWeek;
		this.startTime = startTime;
		this.endTime = endTime;
		this.pricePerHour = pricePerHour;
		this.effectiveFrom = effectiveFrom;
		this.effectiveTo = effectiveTo;
		this.status = status;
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

	public boolean isEffectiveOn(LocalDate date) {
		return !date.isBefore(effectiveFrom) && (effectiveTo == null || !date.isAfter(effectiveTo));
	}

	public boolean contains(LocalTime requestedStart, LocalTime requestedEnd) {
		return !requestedStart.isBefore(startTime) && !requestedEnd.isAfter(endTime);
	}

	public Long getId() {
		return id;
	}

	public Field getField() {
		return field;
	}

	public DayOfWeek getDayOfWeek() {
		return dayOfWeek;
	}

	public LocalTime getStartTime() {
		return startTime;
	}

	public LocalTime getEndTime() {
		return endTime;
	}

	public BigDecimal getPricePerHour() {
		return pricePerHour;
	}

	public LocalDate getEffectiveFrom() {
		return effectiveFrom;
	}

	public LocalDate getEffectiveTo() {
		return effectiveTo;
	}

	public FieldPriceStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
