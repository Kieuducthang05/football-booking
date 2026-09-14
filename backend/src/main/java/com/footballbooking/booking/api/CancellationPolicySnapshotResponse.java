package com.footballbooking.booking.api;

import java.util.List;

import com.footballbooking.booking.domain.CancellationPolicySnapshot;

public record CancellationPolicySnapshotResponse(
		int schemaVersion,
		Long policyId,
		Long policyVersion,
		List<CancellationPolicyTierSnapshotResponse> tiers) {

	static CancellationPolicySnapshotResponse from(CancellationPolicySnapshot snapshot) {
		if (snapshot == null) {
			return null;
		}
		return new CancellationPolicySnapshotResponse(
				snapshot.schemaVersion(),
				snapshot.policyId(),
				snapshot.policyVersion(),
				snapshot.tiers().stream()
						.map(CancellationPolicyTierSnapshotResponse::from)
						.toList());
	}
}
