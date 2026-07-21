package com.footballbooking.payment.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.payment.application.PaymentService;

@RestController
public class OwnerPaymentController {

	private final PaymentService paymentService;

	public OwnerPaymentController(PaymentService paymentService) {
		this.paymentService = paymentService;
	}

	@GetMapping("/api/owner/bookings/{bookingId}/payments")
	public List<PaymentResponse> listForBooking(@PathVariable Long bookingId) {
		return paymentService.listForOwner(bookingId);
	}

	@PatchMapping("/api/owner/payments/{paymentId}/paid")
	public PaymentResponse markCashPaid(@PathVariable Long paymentId) {
		return paymentService.markCashPaid(paymentId);
	}
}
