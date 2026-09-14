package com.footballbooking.booking.api;

import java.math.BigDecimal;

import com.footballbooking.booking.domain.CancellationPolicyTierSnapshot;

public record CancellationPolicyTierSnapshotResponse(
		long cutoffMinutes,
		BigDecimal refundPercentage) {

	static CancellationPolicyTierSnapshotResponse from(CancellationPolicyTierSnapshot tier) {
		return new CancellationPolicyTierSnapshotResponse(
				tier.getCutoffMinutes(),
				tier.getRefundPercentage());
	}
}
