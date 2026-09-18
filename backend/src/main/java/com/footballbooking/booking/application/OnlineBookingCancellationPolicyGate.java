package com.footballbooking.booking.application;

import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.stadium.domain.Stadium;

/**
 * S1-06 cutover gate. S2-05A will provide the authoritative versioned policy
 * source; until then production must fail closed rather than fabricate one.
 */
public interface OnlineBookingCancellationPolicyGate {

	ProvenancedCancellationPolicySnapshot requireValidSnapshot(Stadium stadium);
}
