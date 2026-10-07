package com.footballbooking.payment.application;

import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.domain.PaymentProvider;

/** Test-compilation shim for the disabled pre-S2-02A callback suite. */
public class PaymentSignatureService {
	public String sign(PaymentProvider provider, PaymentCallbackRequest request) {
		throw new UnsupportedOperationException("Generic callback removed by S2-02A");
	}
}
