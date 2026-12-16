package com.footballbooking.payment.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;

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

	@PatchMapping("/api/owner/bookings/{id}/mark-paid")
	@Operation(summary="Record cash collected by the stadium owner before endAt",
			description="Booking-scoped commandKey. 400 invalid body, 401/403 auth, 404 foreign booking, "
					+ "409 PAYMENT_METHOD_NOT_CASH, BOOKING_NOT_PAYABLE, CASH_COLLECTION_CONFLICT or inconsistent claim.")
	public PaymentResponse collectCash(@PathVariable long id, @Valid @RequestBody MarkCashPaidRequest request) {
		return paymentService.collectCash(id, request);
	}

	@PatchMapping("/api/owner/payments/{paymentId}/paid")
	public PaymentResponse markCashPaid(@PathVariable Long paymentId) {
		return paymentService.markCashPaid(paymentId);
	}
}
