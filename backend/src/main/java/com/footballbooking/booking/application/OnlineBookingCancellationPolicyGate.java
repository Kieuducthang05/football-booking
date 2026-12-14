package com.footballbooking.booking.application;

import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.stadium.domain.Stadium;

/**
 * Authoritative versioned stadium policy source for online and offline creation.
 * Missing policy fails closed; historical unknown snapshots are never backfilled.
 */
public interface OnlineBookingCancellationPolicyGate {

	ProvenancedCancellationPolicySnapshot requireValidSnapshot(Stadium stadium);
}
