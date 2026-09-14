package com.footballbooking.booking.domain;

import java.math.BigDecimal;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class CancellationPolicyTierSnapshot {

	@Column(name = "cutoff_minutes", nullable = false, updatable = false)
	private long cutoffMinutes;

	@Column(name = "refund_percentage", nullable = false, precision = 5, scale = 2, updatable = false)
	private BigDecimal refundPercentage;

	protected CancellationPolicyTierSnapshot() {
	}

	private CancellationPolicyTierSnapshot(long cutoffMinutes, BigDecimal refundPercentage) {
		if (cutoffMinutes < 0) {
			throw new IllegalArgumentException("Cancellation cutoff cannot be negative");
		}
		this.refundPercentage = Objects.requireNonNull(refundPercentage, "refundPercentage");
		if (refundPercentage.signum() < 0 || refundPercentage.compareTo(new BigDecimal("100")) > 0) {
			throw new IllegalArgumentException("Refund percentage must be between 0 and 100");
		}
		this.cutoffMinutes = cutoffMinutes;
	}

	public static CancellationPolicyTierSnapshot of(
			long cutoffMinutes,
			BigDecimal refundPercentage) {
		return new CancellationPolicyTierSnapshot(cutoffMinutes, refundPercentage);
	}

	public long getCutoffMinutes() {
		return cutoffMinutes;
	}

	public BigDecimal getRefundPercentage() {
		return refundPercentage;
	}
}
