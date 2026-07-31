package com.footballbooking.booking.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.field.domain.Field;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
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
import jakarta.persistence.Version;

@Entity
@Table(name = "bookings")
public class Booking {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "booking_code", nullable = false, unique = true, length = 30)
	private String bookingCode;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false)
	private User customer;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "field_id", nullable = false)
	private Field field;

	@Column(name = "booking_date", nullable = false)
	private LocalDate bookingDate;

	@Column(name = "start_time", nullable = false)
	private LocalTime startTime;

	@Column(name = "end_time", nullable = false)
	private LocalTime endTime;

	@Column(name = "unit_price", nullable = false, precision = 14, scale = 2)
	private BigDecimal unitPrice;

	@Column(name = "total_price", nullable = false, precision = 14, scale = 2)
	private BigDecimal totalPrice;

	@Enumerated(EnumType.STRING)
	@Column(name = "pricing_mode", nullable = false, length = 20)
	private BookingPricingMode pricingMode;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "slot_template_id")
	private FieldSlotTemplate slotTemplate;

	@Column(name = "slot_duration_minutes")
	private Integer slotDurationMinutes;

	@Column(name = "fixed_slot_price", precision = 14, scale = 2)
	private BigDecimal fixedSlotPrice;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private BookingStatus status;

	@Column(name = "contact_name", nullable = false, length = 100)
	private String contactName;

	@Column(name = "contact_phone", nullable = false, length = 20)
	private String contactPhone;

	@Column(length = 1000)
	private String notes;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Booking() {
	}

	private Booking(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime,
			BigDecimal unitPrice,
			BigDecimal totalPrice,
			String contactName,
			String contactPhone,
			String notes) {
		this.bookingCode = bookingCode;
		this.customer = customer;
		this.field = field;
		this.bookingDate = bookingDate;
		this.startTime = startTime;
		this.endTime = endTime;
		this.unitPrice = unitPrice;
		this.totalPrice = totalPrice;
		this.pricingMode = BookingPricingMode.HOURLY_LEGACY;
		this.status = BookingStatus.PENDING_CONFIRMATION;
		this.contactName = contactName;
		this.contactPhone = contactPhone;
		this.notes = notes;
	}

	public static Booking createFixedSlot(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			FieldSlotTemplate slotTemplate,
			LocalTime startTime,
			LocalTime endTime,
			int durationMinutes,
			BigDecimal fixedSlotPrice,
			String contactName,
			String contactPhone,
			String notes) {
		Booking booking = new Booking(
				bookingCode,
				customer,
				field,
				bookingDate,
				startTime,
				endTime,
				fixedSlotPrice,
				fixedSlotPrice,
				contactName,
				contactPhone,
				notes);
		booking.pricingMode = BookingPricingMode.FIXED_SLOT;
		booking.slotTemplate = slotTemplate;
		booking.slotDurationMinutes = durationMinutes;
		booking.fixedSlotPrice = fixedSlotPrice;
		return booking;
	}

	/**
	 * Builds historical booking fixtures with the snapshots used before fixed
	 * slots. New booking requests must use {@link #createFixedSlot}.
	 */
	public static Booking createLegacySnapshot(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime,
			BigDecimal unitPrice,
			BigDecimal totalPrice,
			String contactName,
			String contactPhone,
			String notes) {
		return new Booking(
				bookingCode,
				customer,
				field,
				bookingDate,
				startTime,
				endTime,
				unitPrice,
				totalPrice,
				contactName,
				contactPhone,
				notes);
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

	public boolean isCancellable() {
		return status == BookingStatus.PENDING_PAYMENT
				|| status == BookingStatus.PENDING_CONFIRMATION
				|| status == BookingStatus.CONFIRMED;
	}

	public void cancel() {
		status = BookingStatus.CANCELLED;
	}

	public void changeStatus(BookingStatus status) {
		this.status = status;
	}

	public Long getId() {
		return id;
	}

	public String getBookingCode() {
		return bookingCode;
	}

	public User getCustomer() {
		return customer;
	}

	public Field getField() {
		return field;
	}

	public LocalDate getBookingDate() {
		return bookingDate;
	}

	public LocalTime getStartTime() {
		return startTime;
	}

	public LocalTime getEndTime() {
		return endTime;
	}

	public BigDecimal getUnitPrice() {
		return unitPrice;
	}

	public BigDecimal getTotalPrice() {
		return totalPrice;
	}

	public BookingPricingMode getPricingMode() {
		return pricingMode;
	}

	public FieldSlotTemplate getSlotTemplate() {
		return slotTemplate;
	}

	public Integer getSlotDurationMinutes() {
		return slotDurationMinutes;
	}

	public BigDecimal getFixedSlotPrice() {
		return fixedSlotPrice;
	}

	public BookingStatus getStatus() {
		return status;
	}

	public String getContactName() {
		return contactName;
	}

	public String getContactPhone() {
		return contactPhone;
	}

	public String getNotes() {
		return notes;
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
