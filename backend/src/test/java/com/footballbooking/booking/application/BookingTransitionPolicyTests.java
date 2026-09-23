package com.footballbooking.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

class BookingTransitionPolicyTests {

	private static final Set<String> ALLOWED_PAIRS = Set.of(
			"PENDING_PAYMENT->CONFIRMED",
			"PENDING_PAYMENT->CANCELLED",
			"PENDING_PAYMENT->EXPIRED",
			"CONFIRMED->CANCELLED",
			"CONFIRMED->COMPLETED");

	private final BookingTransitionPolicy policy = new BookingTransitionPolicy();

	@ParameterizedTest(name = "{0} -> {1} is explicitly {2}")
	@MethodSource("allStatusPairs")
	void exhaustiveAcceptedTransitionTable(
			BookingStatus from,
			BookingStatus to,
			boolean expected) {
		assertThat(policy.isAllowedPair(from, to)).isEqualTo(expected);
	}

	@Test
	void onlineConfirmationRequiresSystemCallbackAndVerifiedPaidEvidence() {
		Fixture fixture = fixture();
		Booking booking = fixture.online();
		Instant now = booking.getCreatedAt().plusSeconds(30);

		assertThatCode(() -> policy.validate(
				booking,
				system(BookingStatus.CONFIRMED,
						BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK),
				new BookingTransitionFacts(true, true, false),
				now)).doesNotThrowAnyException();
		assertDenied(() -> policy.validate(
				booking,
				system(BookingStatus.CONFIRMED,
						BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK),
				BookingTransitionFacts.none(),
				now));
		assertDenied(() -> policy.validate(
				booking,
				userCommand(BookingStatus.CONFIRMED,
						BookingTransitionActor.OWNER,
						BookingTransitionSource.OWNER_OFFLINE_COMPLETION,
						fixture.owner()),
				new BookingTransitionFacts(true, true, false),
				now));
	}

	@Test
	void pendingPaymentCustomerCancellationDoesNotDependOnPaymentOutcome() {
		Fixture fixture = fixture();
		assertThatCode(() -> policy.validate(
				fixture.online(),
				userCommand(BookingStatus.CANCELLED,
						BookingTransitionActor.CUSTOMER,
						BookingTransitionSource.CUSTOMER_CANCEL,
						fixture.customer()),
				new BookingTransitionFacts(false, true, false),
				fixture.online().getCreatedAt()))
				.doesNotThrowAnyException();
	}

	@Test
	void expiryUsesInclusiveExpiresAtBoundaryAndRejectsPaidBooking() {
		Fixture fixture = fixture();
		Booking booking = fixture.online();
		BookingTransitionCommand command = system(
				BookingStatus.EXPIRED,
				BookingTransitionSource.PAYMENT_EXPIRATION);

		assertDenied(() -> policy.validate(
				booking,
				command,
				BookingTransitionFacts.none(),
				booking.getExpiresAt().minusNanos(1)));
		assertThatCode(() -> policy.validate(
				booking,
				command,
				BookingTransitionFacts.none(),
				booking.getExpiresAt())).doesNotThrowAnyException();
		assertDenied(() -> policy.validate(
				booking,
				command,
				new BookingTransitionFacts(false, true, false),
				booking.getExpiresAt()));
	}

	@Test
	void confirmedCancellationIsOnlyBeforeStartForCustomerOrOwningOwner() {
		Fixture fixture = fixture();
		Booking booking = fixture.offline();
		BookingTransitionCommand customer = userCommand(
				BookingStatus.CANCELLED,
				BookingTransitionActor.CUSTOMER,
				BookingTransitionSource.CUSTOMER_CANCEL,
				fixture.customer());
		BookingTransitionCommand owner = userCommand(
				BookingStatus.CANCELLED,
				BookingTransitionActor.OWNER,
				BookingTransitionSource.OWNER_CANCEL,
				fixture.owner());

		assertThatCode(() -> policy.validate(
				booking, customer, BookingTransitionFacts.none(),
				booking.getStartAt().minusNanos(1))).doesNotThrowAnyException();
		assertThatCode(() -> policy.validate(
				booking, owner, BookingTransitionFacts.none(),
				booking.getStartAt().minusNanos(1))).doesNotThrowAnyException();
		assertDenied(() -> policy.validate(
				booking, customer, BookingTransitionFacts.none(), booking.getStartAt()));
		assertDenied(() -> policy.validate(
				booking, owner, BookingTransitionFacts.none(), booking.getStartAt()));
	}

	@Test
	void completionUsesInclusiveEndBoundaryAndOfflineUnpaidCashIsEligible() {
		Fixture fixture = fixture();
		Booking booking = fixture.offline();
		BookingTransitionCommand owner = userCommand(
				BookingStatus.COMPLETED,
				BookingTransitionActor.OWNER,
				BookingTransitionSource.OWNER_OFFLINE_COMPLETION,
				fixture.owner());

		assertDenied(() -> policy.validate(
				booking,
				owner,
				new BookingTransitionFacts(false, false, true),
				booking.getEndAt().minusNanos(1)));
		assertThatCode(() -> policy.validate(
				booking,
				owner,
				new BookingTransitionFacts(false, false, true),
				booking.getEndAt())).doesNotThrowAnyException();
		assertDenied(() -> policy.validate(
				booking,
				owner,
				BookingTransitionFacts.none(),
				booking.getEndAt()));
		assertThatCode(() -> policy.validate(
				booking,
				system(BookingStatus.COMPLETED, BookingTransitionSource.SYSTEM_COMPLETION),
				BookingTransitionFacts.none(),
				booking.getEndAt())).doesNotThrowAnyException();
	}

	@Test
	void terminalAndLegacyStatesCannotReviveOrEnterNewFlow() {
		for (BookingStatus from : Set.of(
				BookingStatus.CANCELLED,
				BookingStatus.EXPIRED,
				BookingStatus.COMPLETED,
				BookingStatus.PENDING_CONFIRMATION,
				BookingStatus.REJECTED)) {
			assertThat(policy.isAllowedPair(from, BookingStatus.CONFIRMED)).isFalse();
		}
		assertThat(policy.isAllowedPair(
				BookingStatus.COMPLETED, BookingStatus.CANCELLED)).isFalse();
		assertThat(policy.isAllowedPair(
				BookingStatus.EXPIRED, BookingStatus.PENDING_PAYMENT)).isFalse();
	}

	private static Stream<Arguments> allStatusPairs() {
		return Stream.of(BookingStatus.values())
				.flatMap(from -> Stream.of(BookingStatus.values())
						.map(to -> Arguments.of(
								from,
								to,
								ALLOWED_PAIRS.contains(from + "->" + to))));
	}

	private BookingTransitionCommand system(
			BookingStatus target,
			BookingTransitionSource source) {
		return new BookingTransitionCommand(
				target,
				BookingTransitionActor.SYSTEM,
				source,
				null,
				"SYSTEM_TEST_REASON",
				UUID.randomUUID().toString());
	}

	private BookingTransitionCommand userCommand(
			BookingStatus target,
			BookingTransitionActor actorType,
			BookingTransitionSource source,
			User actor) {
		return new BookingTransitionCommand(
				target,
				actorType,
				source,
				actor,
				"USER_TEST_REASON",
				UUID.randomUUID().toString());
	}

	private void assertDenied(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
		assertThatThrownBy(callable)
				.isInstanceOf(BusinessException.class)
				.extracting(throwable -> ((BusinessException) throwable).getCode())
				.isEqualTo("BOOKING_STATUS_TRANSITION_NOT_ALLOWED");
	}

	private Fixture fixture() {
		User owner = User.createCustomer(
				"owner@example.com", null, "hash", "Owner");
		owner.changeRole(UserRole.OWNER);
		User customer = User.createCustomer(
				"customer@example.com", null, "hash", "Customer");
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
				stadium,
				"Transition Field",
				FieldType.FIVE_A_SIDE,
				"Grass",
				null);
		FieldSlotTemplate template = mock(FieldSlotTemplate.class);
		LocalDate date = LocalDate.of(2026, 7, 2);
		Instant createdAt = Instant.parse("2026-07-01T00:00:00Z");
		Booking online = Booking.createOnlineFixedSlot(
				"BK-ONLINE",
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
				"BK-OFFLINE",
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
		return new Fixture(owner, customer, online, offline);
	}

	private record Fixture(
			User owner,
			User customer,
			Booking online,
			Booking offline) {
	}
}
