package com.footballbooking.payment.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PaymentCheckoutUrlFactoryTests {

	@Test
	void acceptsHttpsAndLoopbackHttpCheckoutUrls() {
		assertThatCode(() -> factory("https://payments.example.com/checkout")).doesNotThrowAnyException();
		assertThatCode(() -> factory("http://localhost:8080/payment-checkout")).doesNotThrowAnyException();
		assertThatCode(() -> factory("http://127.0.0.1:8080/payment-checkout")).doesNotThrowAnyException();
	}

	@Test
	void rejectsInsecureRemoteAndAmbiguousCheckoutUrls() {
		for (String value : new String[] {
				"http://payments.example.com/checkout",
				"javascript:alert(1)",
				"https://user@payments.example.com/checkout",
				"https://payments.example.com/checkout#fragment",
				"/relative/checkout"
		}) {
			assertThatThrownBy(() -> factory(value))
					.as(value)
					.isInstanceOf(IllegalStateException.class);
		}
	}

	private PaymentCheckoutUrlFactory factory(String checkoutBaseUrl) {
		return new PaymentCheckoutUrlFactory(new PaymentProperties(
				"01234567890123456789012345678901", checkoutBaseUrl));
	}
}
