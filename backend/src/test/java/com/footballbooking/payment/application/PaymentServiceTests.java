package com.footballbooking.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.api.PaymentCallbackStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;

class PaymentServiceTests {

	@Test
	void rejectsUnknownProviderBeforeSignatureOrDatabaseWork() {
		PaymentRepository paymentRepository = mock(PaymentRepository.class);
		RefundRepository refundRepository = mock(RefundRepository.class);
		BookingRepository bookingRepository = mock(BookingRepository.class);
		BookingStatusHistoryRepository historyRepository = mock(BookingStatusHistoryRepository.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		PaymentSignatureService signatureService = mock(PaymentSignatureService.class);
		PaymentCheckoutUrlFactory checkoutUrlFactory = mock(PaymentCheckoutUrlFactory.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		PaymentService service = new PaymentService(
				paymentRepository,
				refundRepository,
				bookingRepository,
				historyRepository,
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
				null);

		BusinessException exception = catchThrowableOfType(
				() -> service.handleCallback("unknown", request, "signature"),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("UNSUPPORTED_PAYMENT_PROVIDER");
		verifyNoInteractions(
				paymentRepository,
				refundRepository,
				bookingRepository,
				historyRepository,
				currentUserProvider,
				signatureService,
				checkoutUrlFactory,
				eventPublisher);
	}
}
