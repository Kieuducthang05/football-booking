package com.footballbooking.payment.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.payment.application.PaymentService;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

	private final PaymentService paymentService;

	public PaymentController(PaymentService paymentService) {
		this.paymentService = paymentService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<PaymentResponse> create(
			@Valid @RequestBody CreatePaymentRequest request,
			HttpServletRequest servletRequest) {
		return ResponseEntity.status(HttpStatus.CREATED).body(
				paymentService.create(request, servletRequest.getRemoteAddr()));
	}

	@GetMapping("/{id}")
	public PaymentResponse getMine(@PathVariable Long id) {
		return paymentService.getMine(id);
	}

	@GetMapping
	public List<PaymentResponse> listMine(@RequestParam Long bookingId) {
		return paymentService.listMine(bookingId);
	}
}
