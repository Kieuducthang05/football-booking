package com.footballbooking.booking.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.EnumSet;
import java.util.UUID;

import com.footballbooking.booking.domain.*;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.demo.MockObservationController.Command;
import com.footballbooking.demo.MockObservationController.Observation;
import com.footballbooking.demo.MockObservationController.Outcome;
import com.footballbooking.demo.MockObservationStore;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.application.PaymentStatusChangedEvent;
import com.footballbooking.payment.domain.*;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("demo")
@ConditionalOnProperty(name = "app.payment.mock.enabled", havingValue = "true")
public class MockCheckoutController {
    private final JdbcTemplate db;
    private final CurrentUserProvider users;
    private final BookingCompletionBoundary boundary;
    private final PaymentRepository payments;
    private final MockObservationStore observations;
    private final BookingTransitionService transitions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public MockCheckoutController(JdbcTemplate db, CurrentUserProvider users, BookingCompletionBoundary boundary,
            PaymentRepository payments, MockObservationStore observations, BookingTransitionService transitions,
            ApplicationEventPublisher events, Clock clock) {
        this.db = db;
        this.users = users;
        this.boundary = boundary;
        this.payments = payments;
        this.observations = observations;
        this.transitions = transitions;
        this.events = events;
        this.clock = clock;
    }

    @PostMapping("/api/demo/bookings/{bookingId}/checkout")
    @Transactional
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Simulate customer checkout on a fixed online booking",
        description = """
            400 invalid command or extra fields, 401 missing login, 403 wrong role, 404 foreign booking.
            409 MOCK_PAYMENT_NOT_OPEN, MOCK_PAYMENT_REQUIRED, MOCK_COMMAND_CONFLICT, MOCK_RETRY_INVALID,
            MOCK_ATTEMPT_UNRESOLVED or inconsistent snapshot/occupancy. Same key and payload reuses evidence.
            FAILURE permits a new key with retryOf. TIMEOUT remains pending. SUCCESS atomically confirms.
            """)
    public Observation checkout(@PathVariable long bookingId, @Valid @RequestBody Command command) {
        var customer = users.requireUserId();
        // Scalar discovery only. Re-read ownership after the day and booking locks.
        if (db.queryForList("SELECT id FROM bookings WHERE id=? AND customer_id=?", bookingId, customer).isEmpty())
            throw new ResourceNotFoundException("Booking not found");
        Booking booking = boundary.lock(bookingId, null);
        if (!customer.equals(booking.getCustomer().getId()))
            throw new ResourceNotFoundException("Booking not found");
        require(booking.getPricingMode() == BookingPricingMode.FIXED_SLOT
                && booking.getOccupancyReference() != null
                && booking.getOccupancyReference().getSourceType() == OccupancySourceType.ONLINE_BOOKING
                && booking.getCancellationPolicySnapshot() != null
                && booking.hasAuthoritativeFinancialSnapshot()
                && "VND".equals(booking.getFinancialSnapshot().getCurrency()), "MOCK_BOOKING_INELIGIBLE");
        var amount = booking.getFinancialSnapshot().getGrossAmount();
        require(amount != null && amount.signum() > 0, "MOCK_AMOUNT_INVALID");
        var existing = payments.findAllByBookingIdAndStatusInForUpdate(bookingId, EnumSet.allOf(PaymentStatus.class));
        require(existing.size() <= 1, "MOCK_PAYMENT_REQUIRED");
        Payment payment;
        if (existing.isEmpty()) {
            requireOpen(booking);
            payment = payments.saveAndFlush(Payment.create(booking, amount, PaymentMethod.MOCK, "MOCK-" + UUID.randomUUID()));
        } else {
            payment = existing.getFirst();
            require(payment.getMethod() == PaymentMethod.MOCK && payment.getProvider() == PaymentProvider.MOCK
                    && payment.getBooking().getId().equals(bookingId), "MOCK_PAYMENT_REQUIRED");
            require(payment.getAmount().compareTo(amount) == 0, "MOCK_AMOUNT_INVALID");
        }

        // Terminal replay must not depend on an active claim or a still-open time window.
        if (payment.getStatus() == PaymentStatus.PAID) {
            var replay = observations.observe(payment.getId(), command);
            require(replay.outcome() != Outcome.SUCCESS || ("APPLIED".equals(replay.effectStatus())
                    && transactionId(replay).equals(payment.getProviderTransactionId())), "MOCK_EFFECT_INCONSISTENT");
            return replay;
        }
        require(payment.getStatus() == PaymentStatus.PENDING, "MOCK_PAYMENT_NOT_OPEN");
        boundary.validateAndLockOccupancy(booking, false);
        var evidence = observations.observe(payment.getId(), command);
        if (evidence.outcome() != Outcome.SUCCESS) return evidence;

        requireOpen(booking);
        require(evidence.bookingId() == bookingId && evidence.paymentId() == payment.getId()
                && evidence.amount().compareTo(amount) == 0 && "VND".equals(evidence.currency())
                && "MOCK".equals(evidence.provenance()) && "NOT_APPLIED".equals(evidence.effectStatus())
                && evidence.observedAt().isBefore(booking.getExpiresAt()), "MOCK_EFFECT_INCONSISTENT");
        payment.markPaid(transactionId(evidence), clock.instant());
        payments.saveAndFlush(payment);
        transitions.execute(booking, new BookingTransitionCommand(BookingStatus.CONFIRMED,
                BookingTransitionActor.SYSTEM, BookingTransitionSource.MOCK_PAYMENT_SUCCESS, null,
                "MOCK_ONLINE_PAYMENT_CONFIRMED", "MOCK-EVENT-" + evidence.eventId()),
                new BookingTransitionFacts(false, true, false, true));
        db.update("""
                INSERT INTO mock_payment_completions(event_id,attempt_id,payment_id,booking_id,applied_at)
                VALUES (?,?,?,?,?)
                """, evidence.eventId(), evidence.attemptId(), payment.getId(), bookingId, Timestamp.from(clock.instant()));
        events.publishEvent(new PaymentStatusChangedEvent(payment.getId(), bookingId, customer,
                booking.getField().getStadium().getOwner().getId(), PaymentStatus.PENDING, PaymentStatus.PAID));
        return observations.list(payment.getId()).getLast();
    }

    private String transactionId(Observation evidence) {
        return "MOCK-" + evidence.attemptId();
    }

    private void requireOpen(Booking booking) {
        require(booking.getStatus() == BookingStatus.PENDING_PAYMENT && booking.getExpiresAt() != null
                && clock.instant().isBefore(booking.getExpiresAt()), "MOCK_PAYMENT_NOT_OPEN");
    }

    private static void require(boolean condition, String code) {
        if (!condition) throw new BusinessException(code, code, HttpStatus.CONFLICT);
    }
}
