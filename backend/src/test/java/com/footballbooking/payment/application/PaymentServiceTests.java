package com.footballbooking.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.security.SecureRandom;
import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.payment.api.CreatePaymentRequest;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;

class PaymentServiceTests {

	@Test
	void rejectsUnconfiguredOnlineMethodBeforeDatabaseOrGatewayWork() {
		PaymentRepository paymentRepository = mock(PaymentRepository.class);
		RefundRepository refundRepository = mock(RefundRepository.class);
		BookingRepository bookingRepository = mock(BookingRepository.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		PaymentAttemptService attemptService = mock(PaymentAttemptService.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		PaymentService service = new PaymentService(
				paymentRepository,
				refundRepository,
				bookingRepository,
				currentUserProvider,
				attemptService,
				eventPublisher,
				new SecureRandom(),
				Clock.systemUTC(), mock(CashCollectionService.class));
		BusinessException exception = catchThrowableOfType(
				() -> service.create(
						new CreatePaymentRequest(1L, PaymentMethod.MOMO),
						"127.0.0.1"),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("PAYMENT_METHOD_NOT_AVAILABLE");
		verifyNoInteractions(
				paymentRepository,
				refundRepository,
				bookingRepository,
				attemptService,
				eventPublisher);
	}
}
