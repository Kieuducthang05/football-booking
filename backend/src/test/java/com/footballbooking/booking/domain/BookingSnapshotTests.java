package com.footballbooking.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class BookingSnapshotTests {

	@Test
	void nativeFinancialSnapshotIsWholeVndAndAuthoritative() {
		BookingFinancialSnapshot snapshot = BookingFinancialSnapshot.nativeVnd(
				new BigDecimal("250000.00"));

		assertThat(snapshot.getBookingPrice()).isEqualByComparingTo("250000");
		assertThat(snapshot.getGrossAmount()).isEqualByComparingTo("250000");
		assertThat(snapshot.getCurrency()).isEqualTo("VND");
		assertThat(snapshot.getProvenance()).isEqualTo(SnapshotProvenance.NATIVE);
		assertThat(snapshot.getProvenance().isAuthoritative()).isTrue();
	}

	@Test
	void fractionalVndAndUnauditedDerivedSnapshotsAreRejected() {
		assertThatIllegalArgumentException()
				.isThrownBy(() -> BookingFinancialSnapshot.nativeVnd(new BigDecimal("1.50")))
				.withMessageContaining("whole");
		assertThatIllegalArgumentException()
				.isThrownBy(() -> BookingFinancialSnapshot.legacyDerivedExactVnd(
						new BigDecimal("100000"),
						new BigDecimal("100000"),
						" ",
						0))
				.withMessageContaining("rule and version");
	}

	@Test
	void derivedSnapshotsRetainAuditableRuleAndComponentSpecificProvenance() {
		BookingFinancialSnapshot financial = BookingFinancialSnapshot.legacyDerivedExactVnd(
				new BigDecimal("180000"),
				new BigDecimal("180000"),
				"IMMUTABLE_RECEIPT_TOTAL_V1",
				1);
		ProvenancedCancellationPolicySnapshot policy =
				ProvenancedCancellationPolicySnapshot.legacyUnknown();

		assertThat(financial.getProvenance())
				.isEqualTo(SnapshotProvenance.LEGACY_DERIVED_EXACT);
		assertThat(financial.getDerivationRule()).isEqualTo("IMMUTABLE_RECEIPT_TOTAL_V1");
		assertThat(financial.getDerivationVersion()).isEqualTo(1);
		assertThat(policy.provenance()).isEqualTo(SnapshotProvenance.LEGACY_UNKNOWN);
		assertThat(policy.snapshot()).isNull();
		assertThat(financial.getProvenance().isAuthoritative()).isTrue();
	}

	@Test
	void policySnapshotShapePreservesIdentityVersionAndCompleteTiers() {
		CancellationPolicySnapshot snapshot = new CancellationPolicySnapshot(
				1,
				42L,
				3L,
				List.of(
						CancellationPolicyTierSnapshot.of(1440, new BigDecimal("100")),
						CancellationPolicyTierSnapshot.of(0, BigDecimal.ZERO)));
		ProvenancedCancellationPolicySnapshot nativeSnapshot =
				ProvenancedCancellationPolicySnapshot.nativeSnapshot(snapshot);

		assertThat(nativeSnapshot.provenance()).isEqualTo(SnapshotProvenance.NATIVE);
		assertThat(nativeSnapshot.snapshot().tiers()).hasSize(2);
		assertThat(nativeSnapshot.snapshot().policyId()).isEqualTo(42L);
		assertThat(nativeSnapshot.snapshot().policyVersion()).isEqualTo(3L);
	}
}
