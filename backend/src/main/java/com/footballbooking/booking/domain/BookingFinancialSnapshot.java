package com.footballbooking.booking.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class BookingFinancialSnapshot {

	public static final String VND = "VND";

	@Column(name = "booking_price_amount", precision = 19, scale = 0, updatable = false)
	private BigDecimal bookingPrice;

	@Column(name = "gross_amount", precision = 19, scale = 0, updatable = false)
	private BigDecimal grossAmount;

	@Column(name = "snapshot_currency", length = 3, updatable = false)
	private String currency;

	@Enumerated(EnumType.STRING)
	@Column(name = "financial_snapshot_provenance", nullable = false, length = 30, updatable = false)
	private SnapshotProvenance provenance;

	@Column(name = "financial_snapshot_derivation_rule", length = 120, updatable = false)
	private String derivationRule;

	@Column(name = "financial_snapshot_derivation_version", updatable = false)
	private Integer derivationVersion;

	protected BookingFinancialSnapshot() {
	}

	private BookingFinancialSnapshot(
			BigDecimal bookingPrice,
			BigDecimal grossAmount,
			String currency,
			SnapshotProvenance provenance,
			String derivationRule,
			Integer derivationVersion) {
		this.provenance = Objects.requireNonNull(provenance, "provenance");
		this.bookingPrice = normalizeAmount(bookingPrice);
		this.grossAmount = normalizeAmount(grossAmount);
		this.currency = currency;
		this.derivationRule = normalizeRule(derivationRule);
		this.derivationVersion = derivationVersion;
		validate();
	}

	public static BookingFinancialSnapshot nativeVnd(BigDecimal bookingPrice) {
		BigDecimal amount = normalizeAmount(bookingPrice);
		return new BookingFinancialSnapshot(
				amount,
				amount,
				VND,
				SnapshotProvenance.NATIVE,
				null,
				null);
	}

	public static BookingFinancialSnapshot legacyExactVnd(
			BigDecimal bookingPrice,
			BigDecimal grossAmount) {
		return new BookingFinancialSnapshot(
				bookingPrice,
				grossAmount,
				VND,
				SnapshotProvenance.LEGACY_EXACT,
				null,
				null);
	}

	public static BookingFinancialSnapshot legacyDerivedExactVnd(
			BigDecimal bookingPrice,
			BigDecimal grossAmount,
			String derivationRule,
			int derivationVersion) {
		return new BookingFinancialSnapshot(
				bookingPrice,
				grossAmount,
				VND,
				SnapshotProvenance.LEGACY_DERIVED_EXACT,
				derivationRule,
				derivationVersion);
	}

	public static BookingFinancialSnapshot legacyUnknown() {
		return new BookingFinancialSnapshot(
				null,
				null,
				null,
				SnapshotProvenance.LEGACY_UNKNOWN,
				null,
				null);
	}

	private void validate() {
		if (provenance == SnapshotProvenance.LEGACY_UNKNOWN) {
			if (bookingPrice != null || grossAmount != null || currency != null
					|| derivationRule != null || derivationVersion != null) {
				throw new IllegalArgumentException("Unknown financial snapshot cannot contain authoritative values");
			}
			return;
		}
		if (bookingPrice == null || grossAmount == null || !VND.equals(currency)) {
			throw new IllegalArgumentException("Authoritative financial snapshot requires whole-VND amounts");
		}
		if (bookingPrice.signum() < 0 || grossAmount.signum() < 0) {
			throw new IllegalArgumentException("Booking snapshot amounts cannot be negative");
		}
		if (provenance == SnapshotProvenance.LEGACY_DERIVED_EXACT) {
			if (derivationRule == null || derivationVersion == null || derivationVersion < 1) {
				throw new IllegalArgumentException("Derived snapshot requires an auditable rule and version");
			}
		}
		else if (derivationRule != null || derivationVersion != null) {
			throw new IllegalArgumentException("Only derived snapshots may contain derivation metadata");
		}
	}

	private static BigDecimal normalizeAmount(BigDecimal value) {
		if (value == null) {
			return null;
		}
		try {
			return value.setScale(0, RoundingMode.UNNECESSARY);
		}
		catch (ArithmeticException exception) {
			throw new IllegalArgumentException("VND booking amounts must be whole values", exception);
		}
	}

	private static String normalizeRule(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	public BigDecimal getBookingPrice() {
		return bookingPrice;
	}

	public BigDecimal getGrossAmount() {
		return grossAmount;
	}

	public String getCurrency() {
		return currency;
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
}
