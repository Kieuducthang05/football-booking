package com.footballbooking.booking.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class BookingTemporalSnapshot {

	public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
	public static final Duration ONLINE_HOLD_DURATION = Duration.ofMinutes(10);
	public static final String LEGACY_DERIVATION_RULE =
			"BOOKING_LOCAL_DATE_TIME_ASIA_HO_CHI_MINH_V1";
	public static final int LEGACY_DERIVATION_VERSION = 1;

	@Column(name = "start_at", updatable = false)
	private Instant startAt;

	@Column(name = "end_at", updatable = false)
	private Instant endAt;

	@Column(name = "expires_at", updatable = false)
	private Instant expiresAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "temporal_snapshot_provenance", nullable = false, length = 30, updatable = false)
	private SnapshotProvenance provenance;

	@Column(name = "temporal_snapshot_derivation_rule", length = 120, updatable = false)
	private String derivationRule;

	@Column(name = "temporal_snapshot_derivation_version", updatable = false)
	private Integer derivationVersion;

	protected BookingTemporalSnapshot() {
	}

	private BookingTemporalSnapshot(
			Instant startAt,
			Instant endAt,
			Instant expiresAt,
			SnapshotProvenance provenance,
			String derivationRule,
			Integer derivationVersion) {
		this.startAt = startAt;
		this.endAt = endAt;
		this.expiresAt = expiresAt;
		this.provenance = Objects.requireNonNull(provenance, "provenance");
		this.derivationRule = normalizeRule(derivationRule);
		this.derivationVersion = derivationVersion;
		validate();
	}

	public static BookingTemporalSnapshot nativeOnlineFixedSlot(
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime,
			Instant createdAt) {
		Instant creationInstant = Objects.requireNonNull(createdAt, "createdAt");
		ResolvedInterval interval = resolveStrict(bookingDate, startTime, endTime);
		return new BookingTemporalSnapshot(
				interval.startAt(),
				interval.endAt(),
				creationInstant.plus(ONLINE_HOLD_DURATION),
				SnapshotProvenance.NATIVE,
				null,
				null);
	}

	public static BookingTemporalSnapshot nativeOfflineFixedSlot(
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime) {
		ResolvedInterval interval = resolveStrict(bookingDate, startTime, endTime);
		return new BookingTemporalSnapshot(
				interval.startAt(),
				interval.endAt(),
				null,
				SnapshotProvenance.NATIVE,
				null,
				null);
	}

	public static ResolvedInterval resolveFixedSlotInterval(
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime) {
		return resolveStrict(bookingDate, startTime, endTime);
	}

	public static BookingTemporalSnapshot legacyDerivedExact(
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime) {
		ResolvedInterval interval = resolveStrict(bookingDate, startTime, endTime);
		return new BookingTemporalSnapshot(
				interval.startAt(),
				interval.endAt(),
				null,
				SnapshotProvenance.LEGACY_DERIVED_EXACT,
				LEGACY_DERIVATION_RULE,
				LEGACY_DERIVATION_VERSION);
	}

	public static BookingTemporalSnapshot legacyUnknown() {
		return new BookingTemporalSnapshot(
				null,
				null,
				null,
				SnapshotProvenance.LEGACY_UNKNOWN,
				null,
				null);
	}

	public boolean overlaps(BookingTemporalSnapshot other) {
		Objects.requireNonNull(other, "other");
		if (!isAuthoritative() || !other.isAuthoritative()) {
			throw new IllegalStateException("Cannot compare an unknown booking interval");
		}
		return startAt.isBefore(other.endAt) && endAt.isAfter(other.startAt);
	}

	public boolean isAuthoritative() {
		return provenance.isAuthoritative();
	}

	public boolean isExpiredAt(Instant instant) {
		if (expiresAt == null) {
			throw new IllegalStateException("Temporal snapshot has no online hold expiry");
		}
		return !Objects.requireNonNull(instant, "instant").isBefore(expiresAt);
	}

	private void validate() {
		if (provenance == SnapshotProvenance.LEGACY_UNKNOWN) {
			if (startAt != null || endAt != null || expiresAt != null
					|| derivationRule != null || derivationVersion != null) {
				throw new IllegalArgumentException(
						"Unknown temporal snapshot cannot contain authoritative values");
			}
			return;
		}
		if (startAt == null || endAt == null || !endAt.isAfter(startAt)) {
			throw new IllegalArgumentException("Authoritative booking interval must have startAt < endAt");
		}
		if (provenance == SnapshotProvenance.LEGACY_DERIVED_EXACT) {
			if (derivationRule == null || derivationVersion == null || derivationVersion < 1) {
				throw new IllegalArgumentException(
						"Derived temporal snapshot requires an auditable rule and version");
			}
		}
		else if (derivationRule != null || derivationVersion != null) {
			throw new IllegalArgumentException(
					"Only derived temporal snapshots may contain derivation metadata");
		}
	}

	private static ResolvedInterval resolveStrict(
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime) {
		LocalDate date = Objects.requireNonNull(bookingDate, "bookingDate");
		LocalDateTime localStart = LocalDateTime.of(
				date,
				Objects.requireNonNull(startTime, "startTime"));
		LocalDateTime localEnd = LocalDateTime.of(
				date,
				Objects.requireNonNull(endTime, "endTime"));
		Instant start = resolveUnambiguous(localStart);
		Instant end = resolveUnambiguous(localEnd);
		if (!end.isAfter(start)) {
			throw new IllegalArgumentException("Booking local interval must have startTime < endTime");
		}
		return new ResolvedInterval(start, end);
	}

	private static Instant resolveUnambiguous(LocalDateTime localDateTime) {
		List<ZoneOffset> validOffsets = BUSINESS_ZONE.getRules().getValidOffsets(localDateTime);
		if (validOffsets.size() != 1) {
			throw new IllegalArgumentException(
					"Booking local time is ambiguous or invalid in Asia/Ho_Chi_Minh");
		}
		return localDateTime.toInstant(validOffsets.getFirst());
	}

	private static String normalizeRule(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	public Instant getStartAt() {
		return startAt;
	}

	public Instant getEndAt() {
		return endAt;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public SnapshotProvenance getProvenance() {
		return provenance;
	}

	public String getDerivationRule() {
		return derivationRule;
	}

	public Integer getDerivationVersion() {
		return derivationVersion;
	}

	public record ResolvedInterval(Instant startAt, Instant endAt) {
	}
}
