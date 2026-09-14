package com.footballbooking.booking.domain;

import java.util.List;
import java.util.Objects;

public record CancellationPolicySnapshot(
		int schemaVersion,
		Long policyId,
		Long policyVersion,
		List<CancellationPolicyTierSnapshot> tiers) {

	public CancellationPolicySnapshot {
		if (schemaVersion < 1) {
			throw new IllegalArgumentException("Cancellation snapshot schema version must be positive");
		}
		tiers = List.copyOf(Objects.requireNonNull(tiers, "tiers"));
		if (tiers.isEmpty()) {
			throw new IllegalArgumentException("Cancellation snapshot requires at least one tier");
		}
	}
}
