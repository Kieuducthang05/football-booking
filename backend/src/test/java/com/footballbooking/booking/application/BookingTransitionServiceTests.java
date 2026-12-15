package com.footballbooking.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingStatusHistory;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

class BookingTransitionServiceTests {

	private final BookingRepository bookingRepository = mock(BookingRepository.class);
	private final BookingStatusHistoryRepository historyRepository =
			mock(BookingStatusHistoryRepository.class);
	private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
	private final ApplicationEventPublisher eventPublisher =
			mock(ApplicationEventPublisher.class);
	private final BookingCompletionBoundary completionBoundary = mock(BookingCompletionBoundary.class);

	@Test
	void invalidTransitionDoesNotMutateBookingOrWriteHistory() {
		Fixture fixture = fixture();
		Booking booking = fixture.offline();
		Instant beforeEnd = booking.getEndAt().minusNanos(1);
		when(bookingRepository.findOwnerOwnedByIdForUpdate(41L, 51L))
				.thenReturn(Optional.of(booking));
		when(completionBoundary.lock(41L, 51L)).thenReturn(booking);
		when(paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(booking.getId()))
				.thenReturn(List.of(Payment.create(
						booking, new BigDecimal("150000"), PaymentMethod.CASH, "cash-1")));

		BookingTransitionService service = serviceAt(beforeEnd);

		assertThatThrownBy(() -> service.completeOfflineByOwner(41L, 51L, "complete-1"))
				.isInstanceOf(BusinessException.class)
				.extracting(error -> ((BusinessException) error).getCode())
				.isEqualTo("BOOKING_STATUS_TRANSITION_NOT_ALLOWED");
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(booking.getCompletedAt()).isNull();
		verify(bookingRepository, never()).saveAndFlush(any());
		verify(historyRepository, never()).saveAndFlush(any());
		verify(eventPublisher, never()).publishEvent(any());
	}

	@Test
	void validOwnerCompletionUsesOneInstantAndWritesCompleteAuditMetadata() {
		Fixture fixture = fixture();
		Booking booking = fixture.offline();
		Instant boundary = booking.getEndAt();
		Payment cash = Payment.create(
				booking, new BigDecimal("150000"), PaymentMethod.CASH, "cash-2");
		when(bookingRepository.findOwnerOwnedByIdForUpdate(42L, 52L))
				.thenReturn(Optional.of(booking));
		when(completionBoundary.lock(42L, 52L)).thenReturn(booking);
		when(paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(booking.getId()))
				.thenReturn(List.of(cash));
		when(bookingRepository.saveAndFlush(booking)).thenReturn(booking);
		when(historyRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

		serviceAt(boundary).completeOfflineByOwner(42L, 52L, "complete-2");

		ArgumentCaptor<BookingStatusHistory> history =
				ArgumentCaptor.forClass(BookingStatusHistory.class);
		verify(historyRepository).saveAndFlush(history.capture());
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.COMPLETED);
		assertThat(booking.getCompletedAt()).isEqualTo(boundary);
		assertThat(history.getValue().getOldStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(history.getValue().getNewStatus()).isEqualTo(BookingStatus.COMPLETED);
		assertThat(history.getValue().getActorType()).isEqualTo(BookingTransitionActor.OWNER);
		assertThat(history.getValue().getChangedBy()).isSameAs(fixture.owner());
		assertThat(history.getValue().getSource())
				.isEqualTo(BookingTransitionSource.OWNER_OFFLINE_COMPLETION);
		assertThat(history.getValue().getReason())
				.isEqualTo("OWNER_COMPLETED_OFFLINE_BOOKING");
		assertThat(history.getValue().getCorrelationId()).isEqualTo("complete-2");
		assertThat(history.getValue().getCreatedAt()).isEqualTo(boundary);
		verify(eventPublisher).publishEvent(any(BookingStatusChangedEvent.class));
	}

	@Test
	void paidConfirmationRequiresMatchingTrustedPaymentEvidence() {
		Fixture fixture = fixture();
		Booking booking = fixture.online();
		Instant paidAt = booking.getCreatedAt().plusSeconds(20);
		Payment payment = Payment.create(
				booking, new BigDecimal("150000"), PaymentMethod.VNPAY, "pay-1");
		when(bookingRepository.saveAndFlush(booking)).thenReturn(booking);
		when(historyRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		BookingTransitionService service = serviceAt(paidAt);

		assertThatThrownBy(() -> service.confirmAfterVerifiedPayment(
				booking, payment, "provider-event-1"))
				.isInstanceOf(BusinessException.class);
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		verify(historyRepository, never()).saveAndFlush(any());

		payment.markPaid("vnpay-transaction-1", paidAt);
		service.confirmAfterVerifiedPayment(booking, payment, "provider-event-1");

		ArgumentCaptor<BookingStatusHistory> history =
				ArgumentCaptor.forClass(BookingStatusHistory.class);
		verify(historyRepository).saveAndFlush(history.capture());
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(history.getValue().getActorType()).isEqualTo(BookingTransitionActor.SYSTEM);
		assertThat(history.getValue().getChangedBy()).isNull();
		assertThat(history.getValue().getSource())
				.isEqualTo(BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK);
		assertThat(history.getValue().getCorrelationId()).isEqualTo("provider-event-1");
	}

	@Test
	void paidMockCannotEnterVerifiedProviderBoundary() {
		Booking booking = fixture().online();
		Instant at = booking.getCreatedAt().plusSeconds(20);
		Payment mock = Payment.create(booking, new BigDecimal("150000"), PaymentMethod.MOCK, "MOCK-1");
		mock.markPaid("MOCK-transaction", at);
		assertThatThrownBy(() -> serviceAt(at).confirmAfterVerifiedPayment(booking, mock, "event"))
				.isInstanceOf(BusinessException.class);
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		verify(historyRepository, never()).saveAndFlush(any());
	}

	@Test
	void amountMismatchCannotConfirmBookingEvenWhenPaymentRowIsPaid() {
		Fixture fixture = fixture();
		Booking booking = fixture.online();
		Instant paidAt = booking.getCreatedAt().plusSeconds(20);
		Payment payment = Payment.create(
				booking, new BigDecimal("149999"), PaymentMethod.VNPAY, "pay-2");
		payment.markPaid("vnpay-transaction-2", paidAt);

		assertThatThrownBy(() -> serviceAt(paidAt).confirmAfterVerifiedPayment(
				booking, payment, "provider-event-2"))
				.isInstanceOf(BusinessException.class)
				.extracting(error -> ((BusinessException) error).getCode())
				.isEqualTo("BOOKING_STATUS_TRANSITION_NOT_ALLOWED");
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		verify(bookingRepository, never()).saveAndFlush(any());
		verify(historyRepository, never()).saveAndFlush(any());
	}

	@Test
	void directCancellationFailsClosedWhenCanonicalOccupancyNeedsAtomicRelease() {
		Fixture fixture = fixture();
		Booking booking = fixture.online();
		booking.attachOccupancy(OccupancyReference.booking(
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.ONLINE_BOOKING));
		when(bookingRepository.findOwnedByIdForUpdate(43L, 53L))
				.thenReturn(Optional.of(booking));

		assertThatThrownBy(() -> serviceAt(booking.getCreatedAt()).cancelPendingPaymentByCustomer(
				43L, 53L, "cancel-occupancy"))
				.isInstanceOf(BusinessException.class)
				.extracting(error -> ((BusinessException) error).getCode())
				.isEqualTo("BOOKING_LIFECYCLE_ORCHESTRATION_REQUIRED");
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		verify(bookingRepository, never()).saveAndFlush(any());
		verify(historyRepository, never()).saveAndFlush(any());
	}

	@Test
	void directExpiryFailsClosedWhenCanonicalOccupancyNeedsAtomicRelease() {
		Fixture fixture = fixture();
		Booking booking = fixture.online();
		booking.attachOccupancy(OccupancyReference.booking(
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.ONLINE_BOOKING));
		when(bookingRepository.findByIdForUpdate(44L)).thenReturn(Optional.of(booking));

		assertThatThrownBy(() -> serviceAt(booking.getExpiresAt()).expirePendingPayment(
				44L, "expire-occupancy"))
				.isInstanceOf(BusinessException.class)
				.extracting(error -> ((BusinessException) error).getCode())
				.isEqualTo("BOOKING_LIFECYCLE_ORCHESTRATION_REQUIRED");
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		verify(bookingRepository, never()).saveAndFlush(any());
		verify(historyRepository, never()).saveAndFlush(any());
	}

	private BookingTransitionService serviceAt(Instant instant) {
		return new BookingTransitionService(
				bookingRepository,
				historyRepository,
				paymentRepository,
				new BookingTransitionPolicy(),
				eventPublisher,
				Clock.fixed(instant, ZoneOffset.UTC), completionBoundary);
	}

	private Fixture fixture() {
		User owner = User.createCustomer("owner@example.com", null, "hash", "Owner");
		owner.changeRole(UserRole.OWNER);
		User customer = User.createCustomer("customer@example.com", null, "hash", "Customer");
		Stadium stadium = Stadium.create(
				owner,
				"Transition Stadium",
				null,
				"1 Guard Street",
				"Ward",
				"District",
				"Ho Chi Minh City",
				"+84901234567",
				StadiumStatus.ACTIVE);
		Field field = Field.create(
				stadium, "Transition Field", FieldType.FIVE_A_SIDE, "Grass", null);
		FieldSlotTemplate template = mock(FieldSlotTemplate.class);
		LocalDate date = LocalDate.of(2026, 7, 2);
		Instant createdAt = Instant.parse("2026-07-01T00:00:00Z");
		Booking online = Booking.createOnlineFixedSlot(
				"BK-ONLINE-SERVICE",
				customer,
				field,
				date,
				template,
				LocalTime.of(10, 0),
				LocalTime.of(11, 0),
				60,
				new BigDecimal("150000"),
				ProvenancedCancellationPolicySnapshot.legacyUnknown(),
				UUID.randomUUID(),
				"fingerprint",
				createdAt,
				"Customer",
				"+84901234567",
				null);
		Booking offline = Booking.createOfflineFixedSlot(
				"BK-OFFLINE-SERVICE",
				customer,
				field,
				date,
				template,
				LocalTime.of(10, 0),
				LocalTime.of(11, 0),
				60,
				new BigDecimal("150000"),
				createdAt,
				"Customer",
				"+84901234567",
				null);
		return new Fixture(owner, online, offline);
	}

	private record Fixture(User owner, Booking online, Booking offline) {
	}
}
