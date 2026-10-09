package com.footballbooking.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.api.PaymentCallbackStatus;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;

class PaymentServiceTests {

	@Test
	void invalidSignatureIsRejectedBeforeDatabaseWorkOrEvents() {
		var payments = mock(PaymentRepository.class);
		var refunds = mock(RefundRepository.class);
		var bookings = mock(BookingRepository.class);
		var currentUser = mock(CurrentUserProvider.class);
		var checkout = mock(PaymentCheckoutUrlFactory.class);
		var events = mock(ApplicationEventPublisher.class);
		var signatures = new PaymentSignatureService(new PaymentProperties(
				"test-only-payment-callback-secret-at-least-32-bytes", "https://example.test/checkout"));
		Instant now = Instant.parse("2026-10-10T00:00:00Z");
		var service = new PaymentService(payments, refunds, bookings, currentUser, signatures,
				checkout, events, new SecureRandom(), Clock.fixed(now, ZoneOffset.UTC));
		var request = new PaymentCallbackRequest("PAY-reference", "transaction-1", new BigDecimal("100000"),
				PaymentCallbackStatus.PAID, now, null);
		BusinessException error = catchThrowableOfType(
				() -> service.handleCallback("VNPAY", request, "0".repeat(64)), BusinessException.class);
		assertThat(error.getCode()).isEqualTo("INVALID_PAYMENT_SIGNATURE");
		verifyNoInteractions(payments, refunds, bookings, currentUser, checkout, events);
	}

	@Test
	void rejectsExpiredSignedCallbackBeforeDatabaseWork() {
		PaymentRepository paymentRepository = mock(PaymentRepository.class);
		RefundRepository refundRepository = mock(RefundRepository.class);
		BookingRepository bookingRepository = mock(BookingRepository.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		PaymentSignatureService signatureService = mock(PaymentSignatureService.class);
		PaymentCheckoutUrlFactory checkoutUrlFactory = mock(PaymentCheckoutUrlFactory.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		Instant now = Instant.parse("2026-09-30T12:00:00Z");
		PaymentService service = new PaymentService(
				paymentRepository,
				refundRepository,
				bookingRepository,
				currentUserProvider,
				signatureService,
				checkoutUrlFactory,
				eventPublisher,
				new SecureRandom(),
				Clock.fixed(now, ZoneOffset.UTC));
		PaymentCallbackRequest request = new PaymentCallbackRequest(
				"PAY-reference",
				"transaction-1",
				new BigDecimal("100000.00"),
				PaymentCallbackStatus.PAID,
				now.minusSeconds(301),
				null);
		when(signatureService.verify(PaymentProvider.VNPAY, request, "signature"))
				.thenReturn(true);

		BusinessException exception = catchThrowableOfType(
				() -> service.handleCallback("VNPAY", request, "signature"),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("PAYMENT_CALLBACK_EXPIRED");
		verifyNoInteractions(
				paymentRepository,
				refundRepository,
				bookingRepository,
				currentUserProvider,
				checkoutUrlFactory,
				eventPublisher);
	}

	@Test
	void rejectsUnknownProviderBeforeSignatureOrDatabaseWork() {
		PaymentRepository paymentRepository = mock(PaymentRepository.class);
		RefundRepository refundRepository = mock(RefundRepository.class);
		BookingRepository bookingRepository = mock(BookingRepository.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		PaymentSignatureService signatureService = mock(PaymentSignatureService.class);
		PaymentCheckoutUrlFactory checkoutUrlFactory = mock(PaymentCheckoutUrlFactory.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		PaymentService service = new PaymentService(
				paymentRepository,
				refundRepository,
				bookingRepository,
				currentUserProvider,
				signatureService,
				checkoutUrlFactory,
				eventPublisher,
				new SecureRandom(),
				Clock.systemUTC());
		PaymentCallbackRequest request = new PaymentCallbackRequest(
				"PAY-reference",
				"transaction-1",
				new BigDecimal("100000.00"),
				PaymentCallbackStatus.PAID,
				Instant.EPOCH,
				null);

		BusinessException exception = catchThrowableOfType(
				() -> service.handleCallback("unknown", request, "signature"),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("UNSUPPORTED_PAYMENT_PROVIDER");
		verifyNoInteractions(
				paymentRepository,
				refundRepository,
				bookingRepository,
				currentUserProvider,
				signatureService,
				checkoutUrlFactory,
				eventPublisher);
	}
}
