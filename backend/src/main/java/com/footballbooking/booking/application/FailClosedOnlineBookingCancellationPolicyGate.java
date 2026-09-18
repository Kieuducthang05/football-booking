package com.footballbooking.booking.application;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.stadium.domain.Stadium;

@Component
public class FailClosedOnlineBookingCancellationPolicyGate
		implements OnlineBookingCancellationPolicyGate {

	@Override
	public ProvenancedCancellationPolicySnapshot requireValidSnapshot(Stadium stadium) {
		throw new BusinessException(
				"CANCELLATION_POLICY_REQUIRED",
				"Online booking is unavailable until this stadium has a valid cancellation policy",
				HttpStatus.CONFLICT);
	}
}
