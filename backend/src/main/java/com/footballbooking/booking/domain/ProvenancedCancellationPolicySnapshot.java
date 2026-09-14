package com.footballbooking.booking.domain;

import java.util.Objects;

public record ProvenancedCancellationPolicySnapshot(
		CancellationPolicySnapshot snapshot,
		SnapshotProvenance provenance,
		String derivationRule,
		Integer derivationVersion) {

	public ProvenancedCancellationPolicySnapshot {
		Objects.requireNonNull(provenance, "provenance");
		derivationRule = normalizeRule(derivationRule);
		if (provenance == SnapshotProvenance.LEGACY_UNKNOWN) {
			if (snapshot != null || derivationRule != null || derivationVersion != null) {
				throw new IllegalArgumentException("Unknown policy snapshot cannot contain authoritative values");
			}
		}
		else if (snapshot == null) {
			throw new IllegalArgumentException("Authoritative policy provenance requires a complete snapshot");
		}
		if (provenance == SnapshotProvenance.LEGACY_DERIVED_EXACT) {
			if (derivationRule == null || derivationVersion == null || derivationVersion < 1) {
				throw new IllegalArgumentException("Derived policy snapshot requires an auditable rule and version");
			}
		}
		else if (derivationRule != null || derivationVersion != null) {
			throw new IllegalArgumentException("Only derived policy snapshots may contain derivation metadata");
		}
	}

	public static ProvenancedCancellationPolicySnapshot nativeSnapshot(
			CancellationPolicySnapshot snapshot) {
		return new ProvenancedCancellationPolicySnapshot(
				Objects.requireNonNull(snapshot, "snapshot"),
				SnapshotProvenance.NATIVE,
				null,
				null);
	}

	public static ProvenancedCancellationPolicySnapshot legacyExact(
			CancellationPolicySnapshot snapshot) {
		return new ProvenancedCancellationPolicySnapshot(
				Objects.requireNonNull(snapshot, "snapshot"),
				SnapshotProvenance.LEGACY_EXACT,
				null,
				null);
	}

	public static ProvenancedCancellationPolicySnapshot legacyDerivedExact(
			CancellationPolicySnapshot snapshot,
			String derivationRule,
			int derivationVersion) {
		return new ProvenancedCancellationPolicySnapshot(
				Objects.requireNonNull(snapshot, "snapshot"),
				SnapshotProvenance.LEGACY_DERIVED_EXACT,
				derivationRule,
				derivationVersion);
	}

	public static ProvenancedCancellationPolicySnapshot legacyUnknown() {
		return new ProvenancedCancellationPolicySnapshot(
				null,
				SnapshotProvenance.LEGACY_UNKNOWN,
				null,
				null);
	}

	public boolean isAuthoritative() {
		return provenance.isAuthoritative();
	}

	private static String normalizeRule(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
