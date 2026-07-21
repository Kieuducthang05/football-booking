package com.footballbooking.payment.api;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.payment.application.PaymentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/payments/callbacks")
public class PaymentCallbackController {

	private final PaymentService paymentService;

	public PaymentCallbackController(PaymentService paymentService) {
		this.paymentService = paymentService;
	}

	@PostMapping("/{provider}")
	public PaymentResponse callback(
			@PathVariable String provider,
			@RequestHeader(value = "X-Payment-Signature", required = false) String signature,
			@Valid @RequestBody PaymentCallbackRequest request) {
		return paymentService.handleCallback(provider, request, signature);
	}
}
