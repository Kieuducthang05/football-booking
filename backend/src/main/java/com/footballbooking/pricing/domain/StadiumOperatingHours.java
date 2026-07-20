package com.footballbooking.pricing.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;

import com.footballbooking.stadium.domain.Stadium;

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
@Table(name = "stadium_operating_hours")
public class StadiumOperatingHours {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "stadium_id", nullable = false)
	private Stadium stadium;

	@Enumerated(EnumType.STRING)
	@Column(name = "day_of_week", nullable = false, length = 9)
	private DayOfWeek dayOfWeek;

	@Column(name = "open_time")
	private LocalTime openTime;

	@Column(name = "close_time")
	private LocalTime closeTime;

	@Column(name = "is_closed", nullable = false)
	private boolean closed;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected StadiumOperatingHours() {
	}

	private StadiumOperatingHours(
			Stadium stadium,
			DayOfWeek dayOfWeek,
			LocalTime openTime,
			LocalTime closeTime,
			boolean closed) {
		this.stadium = stadium;
		this.dayOfWeek = dayOfWeek;
		this.openTime = openTime;
		this.closeTime = closeTime;
		this.closed = closed;
	}

	public static StadiumOperatingHours create(
			Stadium stadium,
			DayOfWeek dayOfWeek,
			LocalTime openTime,
			LocalTime closeTime,
			boolean closed) {
		return new StadiumOperatingHours(stadium, dayOfWeek, openTime, closeTime, closed);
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

	public Stadium getStadium() {
		return stadium;
	}

	public DayOfWeek getDayOfWeek() {
		return dayOfWeek;
	}

	public LocalTime getOpenTime() {
		return openTime;
	}

	public LocalTime getCloseTime() {
		return closeTime;
	}

	public boolean isClosed() {
		return closed;
	}
}
