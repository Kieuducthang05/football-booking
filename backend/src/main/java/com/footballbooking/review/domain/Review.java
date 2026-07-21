package com.footballbooking.review.domain;

import java.time.Instant;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.stadium.domain.Stadium;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

@Entity
@Table(
		name = "reviews",
		uniqueConstraints = @UniqueConstraint(name = "uk_reviews_booking_id", columnNames = "booking_id"))
public class Review {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false, updatable = false)
	private Booking booking;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, updatable = false)
	private User customer;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "stadium_id", nullable = false, updatable = false)
	private Stadium stadium;

	@Column(nullable = false)
	private int rating;

	@Column(length = 2000)
	private String comment;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReviewStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Review() {
	}

	private Review(Booking booking, User customer, Stadium stadium, int rating, String comment) {
		this.booking = booking;
		this.customer = customer;
		this.stadium = stadium;
		this.rating = rating;
		this.comment = comment;
		this.status = ReviewStatus.PUBLISHED;
	}

	public static Review create(
			Booking booking,
			User customer,
			Stadium stadium,
			int rating,
			String comment) {
		return new Review(booking, customer, stadium, rating, comment);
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

	public void update(int rating, String comment) {
		this.rating = rating;
		this.comment = comment;
	}

	public void delete() {
		status = ReviewStatus.DELETED;
	}

	public Long getId() {
		return id;
	}

	public Booking getBooking() {
		return booking;
	}

	public User getCustomer() {
		return customer;
	}

	public Stadium getStadium() {
		return stadium;
	}

	public int getRating() {
		return rating;
	}

	public String getComment() {
		return comment;
	}

	public ReviewStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
