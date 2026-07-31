package com.footballbooking.pricing.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "field_slot_templates")
public class FieldSlotTemplate {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "slot_plan_id", nullable = false)
	private FieldSlotPlan plan;

	@Column(name = "start_time", nullable = false)
	private LocalTime startTime;

	@Column(name = "end_time", nullable = false)
	private LocalTime endTime;

	@Column(name = "price_amount", nullable = false, precision = 14, scale = 2)
	private BigDecimal priceAmount;

	@Column(name = "is_bookable", nullable = false)
	private boolean bookable;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected FieldSlotTemplate() {
	}

	private FieldSlotTemplate(
			FieldSlotPlan plan,
			LocalTime startTime,
			BigDecimal priceAmount,
			boolean bookable,
			int displayOrder) {
		this.plan = plan;
		this.startTime = startTime;
		this.endTime = plan.calculateEndTime(startTime);
		this.priceAmount = priceAmount;
		this.bookable = bookable;
		this.displayOrder = displayOrder;
	}

	static FieldSlotTemplate create(
			FieldSlotPlan plan,
			LocalTime startTime,
			BigDecimal priceAmount,
			boolean bookable,
			int displayOrder) {
		return new FieldSlotTemplate(plan, startTime, priceAmount, bookable, displayOrder);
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

	public void changeStartTime(LocalTime startTime) {
		this.startTime = startTime;
		this.endTime = plan.calculateEndTime(startTime);
	}

	public void changePrice(BigDecimal priceAmount) {
		this.priceAmount = priceAmount;
	}

	public void changeBookable(boolean bookable) {
		this.bookable = bookable;
	}

	public void changeDisplayOrder(int displayOrder) {
		this.displayOrder = displayOrder;
	}

	public Long getId() {
		return id;
	}

	public FieldSlotPlan getPlan() {
		return plan;
	}

	public LocalTime getStartTime() {
		return startTime;
	}

	public LocalTime getEndTime() {
		return endTime;
	}

	public BigDecimal getPriceAmount() {
		return priceAmount;
	}

	public boolean isBookable() {
		return bookable;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public long getVersion() {
		return version;
	}
}
