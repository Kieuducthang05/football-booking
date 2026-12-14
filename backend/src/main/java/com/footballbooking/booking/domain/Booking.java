package com.footballbooking.booking.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.footballbooking.field.domain.Field;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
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
import jakarta.persistence.OrderColumn;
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

	@Embedded
	private OccupancyReference occupancyReference;

	@Column(name = "create_command_key", updatable = false)
	private UUID createCommandKey;

	@Column(name = "create_command_fingerprint", length = 64, updatable = false)
	private String createCommandFingerprint;

	@Column(name = "slot_duration_minutes")
	private Integer slotDurationMinutes;

	@Column(name = "fixed_slot_price", precision = 14, scale = 2)
	private BigDecimal fixedSlotPrice;

	@Embedded
	private BookingFinancialSnapshot financialSnapshot;

	@Embedded
	private BookingTemporalSnapshot temporalSnapshot;

	@Column(name = "completed_at")
	private Instant completedAt;

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "cancellation_policy_snapshot_provenance", nullable = false, length = 30, updatable = false)
	private SnapshotProvenance cancellationPolicySnapshotProvenance;

	@Column(name = "cancellation_policy_snapshot_derivation_rule", length = 120, updatable = false)
	private String cancellationPolicySnapshotDerivationRule;

	@Column(name = "cancellation_policy_snapshot_derivation_version", updatable = false)
	private Integer cancellationPolicySnapshotDerivationVersion;

	@Column(name = "cancellation_policy_snapshot_schema_version", updatable = false)
	private Integer cancellationPolicySnapshotSchemaVersion;

	@Column(name = "cancellation_policy_id", updatable = false)
	private Long cancellationPolicyId;

	@Column(name = "cancellation_policy_version", updatable = false)
	private Long cancellationPolicyVersion;

	@ElementCollection(fetch = FetchType.LAZY)
	@CollectionTable(
			name = "booking_cancellation_policy_snapshot_tiers",
			joinColumns = @JoinColumn(name = "booking_id", nullable = false))
	@OrderColumn(name = "tier_order")
	private List<CancellationPolicyTierSnapshot> cancellationPolicySnapshotTiers = new ArrayList<>();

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
			BookingTemporalSnapshot temporalSnapshot,
			Instant creationInstant,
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
		this.financialSnapshot = BookingFinancialSnapshot.legacyExactVnd(totalPrice, totalPrice);
		this.temporalSnapshot = Objects.requireNonNull(temporalSnapshot, "temporalSnapshot");
		applyCancellationPolicySnapshot(ProvenancedCancellationPolicySnapshot.legacyUnknown());
		this.pricingMode = BookingPricingMode.HOURLY_LEGACY;
		this.status = BookingStatus.PENDING_CONFIRMATION;
		this.contactName = contactName;
		this.contactPhone = contactPhone;
		this.notes = notes;
		this.createdAt = Objects.requireNonNull(creationInstant, "creationInstant");
		this.updatedAt = creationInstant;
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
			Instant creationInstant,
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
				BookingTemporalSnapshot.nativeOnlineFixedSlot(
						bookingDate,
						startTime,
						endTime,
						creationInstant),
				creationInstant,
				contactName,
				contactPhone,
				notes);
		booking.pricingMode = BookingPricingMode.FIXED_SLOT;
		booking.slotTemplate = slotTemplate;
		booking.slotDurationMinutes = durationMinutes;
		booking.fixedSlotPrice = fixedSlotPrice;
		booking.financialSnapshot = BookingFinancialSnapshot.nativeVnd(fixedSlotPrice);
		return booking;
	}

	/**
	 * Future cutover entry point for S2-05A. The policy is supplied by the
	 * authoritative server-side policy source and is attached before the booking
	 * is first persisted.
	 */
	public static Booking createFixedSlotWithPolicySnapshot(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			FieldSlotTemplate slotTemplate,
			LocalTime startTime,
			LocalTime endTime,
			int durationMinutes,
			BigDecimal fixedSlotPrice,
			ProvenancedCancellationPolicySnapshot policySnapshot,
			Instant creationInstant,
			String contactName,
			String contactPhone,
			String notes) {
		Booking booking = createFixedSlot(
				bookingCode,
				customer,
				field,
				bookingDate,
				slotTemplate,
				startTime,
				endTime,
				durationMinutes,
				fixedSlotPrice,
				creationInstant,
				contactName,
				contactPhone,
				notes);
		booking.applyCancellationPolicySnapshot(policySnapshot);
		return booking;
	}

	public static Booking createOnlineFixedSlot(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			FieldSlotTemplate slotTemplate,
			LocalTime startTime,
			LocalTime endTime,
			int durationMinutes,
			BigDecimal fixedSlotPrice,
			ProvenancedCancellationPolicySnapshot policySnapshot,
			UUID createCommandKey,
			String createCommandFingerprint,
			Instant creationInstant,
			String contactName,
			String contactPhone,
			String notes) {
		Booking booking = createFixedSlotWithPolicySnapshot(
				bookingCode,
				customer,
				field,
				bookingDate,
				slotTemplate,
				startTime,
				endTime,
				durationMinutes,
				fixedSlotPrice,
				policySnapshot,
				creationInstant,
				contactName,
				contactPhone,
				notes);
		booking.status = BookingStatus.PENDING_PAYMENT;
		booking.createCommandKey = Objects.requireNonNull(
				createCommandKey, "createCommandKey");
		booking.createCommandFingerprint = Objects.requireNonNull(
				createCommandFingerprint, "createCommandFingerprint");
		return booking;
	}

	public static Booking createOfflineFixedSlot(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			FieldSlotTemplate slotTemplate,
			LocalTime startTime,
			LocalTime endTime,
			int durationMinutes,
			BigDecimal fixedSlotPrice,
			Instant creationInstant,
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
				BookingTemporalSnapshot.nativeOfflineFixedSlot(
						bookingDate, startTime, endTime),
				creationInstant,
				contactName,
				contactPhone,
				notes);
		booking.pricingMode = BookingPricingMode.FIXED_SLOT;
		booking.slotTemplate = slotTemplate;
		booking.slotDurationMinutes = durationMinutes;
		booking.fixedSlotPrice = fixedSlotPrice;
		booking.financialSnapshot = BookingFinancialSnapshot.nativeVnd(fixedSlotPrice);
		booking.status = BookingStatus.CONFIRMED;
		return booking;
	}

	public static Booking createOfflineFixedSlotWithPolicy(
			String bookingCode,
			User customer,
			Field field,
			LocalDate bookingDate,
			FieldSlotTemplate slotTemplate,
			LocalTime startTime,
			LocalTime endTime,
			int durationMinutes,
			BigDecimal fixedSlotPrice,
			ProvenancedCancellationPolicySnapshot policySnapshot,
			Instant creationInstant,
			String contactName,
			String contactPhone,
			String notes) {
		if (policySnapshot == null || policySnapshot.provenance() != SnapshotProvenance.NATIVE
				|| policySnapshot.snapshot().policyId() == null || policySnapshot.snapshot().policyVersion() == null) {
			throw new IllegalArgumentException("Offline booking requires a sourced native policy snapshot");
		}
		Booking booking = createOfflineFixedSlot(
                bookingCode, customer, field, bookingDate, slotTemplate, startTime, endTime,
                durationMinutes, fixedSlotPrice, creationInstant, contactName, contactPhone, notes);
		booking.applyCancellationPolicySnapshot(policySnapshot);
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
			Instant creationInstant,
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
				BookingTemporalSnapshot.legacyDerivedExact(
						bookingDate,
						startTime,
						endTime),
				creationInstant,
				contactName,
				contactPhone,
				notes);
	}

	@PrePersist
	void prePersist() {
		if (financialSnapshot == null || temporalSnapshot == null
				|| cancellationPolicySnapshotProvenance == null) {
			throw new IllegalStateException("Booking snapshot provenance is mandatory");
		}
		if ((createCommandKey == null) != (createCommandFingerprint == null)) {
			throw new IllegalStateException(
					"Booking create command key and fingerprint must be stored together");
		}
		if (createdAt == null || updatedAt == null) {
			throw new IllegalStateException("Booking creation timestamps are mandatory");
		}
	}

	@PreUpdate
	void preUpdate() {
		if (updatedAt == null) {
			throw new IllegalStateException("Booking updatedAt is mandatory");
		}
	}

	/**
	 * Mutation hook reserved for BookingTransitionService after policy validation.
	 * Production callers must never invoke this method directly.
	 */
	public void applyGuardedTransition(BookingStatus status, Instant transitionAt) {
		Instant occurredAt = Objects.requireNonNull(transitionAt, "transitionAt");
		this.status = Objects.requireNonNull(status, "status");
		if (status == BookingStatus.COMPLETED && completedAt == null) {
			completedAt = occurredAt;
		}
		if (status == BookingStatus.CANCELLED && cancelledAt == null) {
			cancelledAt = occurredAt;
		}
		updatedAt = occurredAt;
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

	public OccupancyReference getOccupancyReference() {
		return occupancyReference;
	}

	public UUID getCreateCommandKey() {
		return createCommandKey;
	}

	public String getCreateCommandFingerprint() {
		return createCommandFingerprint;
	}

	public void attachOccupancy(OccupancyReference occupancyReference) {
		if (this.occupancyReference != null) {
			throw new IllegalStateException("Booking already has an occupancy claim");
		}
		if (occupancyReference == null
				|| !occupancyReference.getSourceType().isBookingSource()) {
			throw new IllegalArgumentException("Booking requires a booking occupancy source");
		}
		this.occupancyReference = occupancyReference;
	}

	public void replaceOccupancy(
			UUID expectedOccupancyId,
			OccupancyReference replacement) {
		if (occupancyReference == null
				|| !occupancyReference.getOccupancyId().equals(expectedOccupancyId)) {
			throw new IllegalStateException(
					"Booking no longer references the expected occupancy claim");
		}
		if (replacement == null || !replacement.getSourceType().isBookingSource()) {
			throw new IllegalArgumentException("Booking requires a booking occupancy source");
		}
		if (!occupancyReference.getSourceId().equals(replacement.getSourceId())) {
			throw new IllegalArgumentException(
					"Booking occupancy replacement must preserve source identity");
		}
		this.occupancyReference = replacement;
	}

	public Integer getSlotDurationMinutes() {
		return slotDurationMinutes;
	}

	public BigDecimal getFixedSlotPrice() {
		return fixedSlotPrice;
	}

	public BookingFinancialSnapshot getFinancialSnapshot() {
		return financialSnapshot;
	}

	public BookingTemporalSnapshot getTemporalSnapshot() {
		return temporalSnapshot;
	}

	public SnapshotProvenance getTemporalSnapshotProvenance() {
		return temporalSnapshot.getProvenance();
	}

	public Instant getStartAt() {
		return temporalSnapshot.getStartAt();
	}

	public Instant getEndAt() {
		return temporalSnapshot.getEndAt();
	}

	public Instant getExpiresAt() {
		return temporalSnapshot.getExpiresAt();
	}

	public Instant getCompletedAt() {
		return completedAt;
	}

	public Instant getCancelledAt() {
		return cancelledAt;
	}

	public SnapshotProvenance getFinancialSnapshotProvenance() {
		return financialSnapshot.getProvenance();
	}

	public SnapshotProvenance getCancellationPolicySnapshotProvenance() {
		return cancellationPolicySnapshotProvenance;
	}

	public String getCancellationPolicySnapshotDerivationRule() {
		return cancellationPolicySnapshotDerivationRule;
	}

	public Integer getCancellationPolicySnapshotDerivationVersion() {
		return cancellationPolicySnapshotDerivationVersion;
	}

	public CancellationPolicySnapshot getCancellationPolicySnapshot() {
		if (!cancellationPolicySnapshotProvenance.isAuthoritative()) {
			return null;
		}
		return new CancellationPolicySnapshot(
				cancellationPolicySnapshotSchemaVersion,
				cancellationPolicyId,
				cancellationPolicyVersion,
				cancellationPolicySnapshotTiers);
	}

	public boolean hasAuthoritativeFinancialSnapshot() {
		return financialSnapshot != null && financialSnapshot.getProvenance().isAuthoritative();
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

	private void applyCancellationPolicySnapshot(
			ProvenancedCancellationPolicySnapshot policySnapshot) {
		if (policySnapshot == null) {
			throw new IllegalArgumentException("Policy snapshot provenance is required");
		}
		this.cancellationPolicySnapshotProvenance = policySnapshot.provenance();
		this.cancellationPolicySnapshotDerivationRule = policySnapshot.derivationRule();
		this.cancellationPolicySnapshotDerivationVersion = policySnapshot.derivationVersion();
		this.cancellationPolicySnapshotTiers.clear();
		CancellationPolicySnapshot snapshot = policySnapshot.snapshot();
		if (snapshot == null) {
			this.cancellationPolicySnapshotSchemaVersion = null;
			this.cancellationPolicyId = null;
			this.cancellationPolicyVersion = null;
			return;
		}
		this.cancellationPolicySnapshotSchemaVersion = snapshot.schemaVersion();
		this.cancellationPolicyId = snapshot.policyId();
		this.cancellationPolicyVersion = snapshot.policyVersion();
		this.cancellationPolicySnapshotTiers.addAll(snapshot.tiers());
	}
}
