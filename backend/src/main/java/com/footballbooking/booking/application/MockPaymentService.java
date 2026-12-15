package com.footballbooking.booking.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;

import com.footballbooking.booking.domain.*;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.demo.DemoRefundStore;
import com.footballbooking.demo.MockObservationController.Command;
import com.footballbooking.demo.MockObservationController.Observation;
import com.footballbooking.demo.MockObservationController.Outcome;
import com.footballbooking.demo.MockObservationStore;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.application.PaymentStatusChangedEvent;
import com.footballbooking.payment.domain.*;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@Profile("demo")
@ConditionalOnProperty(name = "app.payment.mock.enabled", havingValue = "true")
public class MockPaymentService {
    private final JdbcTemplate db;
    private final CurrentUserProvider users;
    private final BookingCompletionBoundary boundary;
    private final PaymentRepository payments;
    private final MockObservationStore observations;
    private final BookingTransitionService transitions;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final DemoExpiry expiry;
    private final DemoRefundStore refunds;

    public MockPaymentService(JdbcTemplate db, CurrentUserProvider users, BookingCompletionBoundary boundary,
            PaymentRepository payments, MockObservationStore observations, BookingTransitionService transitions,
            ApplicationEventPublisher events, Clock clock, DemoExpiry expiry, DemoRefundStore refunds) {
        this.expiry = expiry;
        this.refunds = refunds;
        this.db = db;
        this.users = users;
        this.boundary = boundary;
        this.payments = payments;
        this.observations = observations;
        this.transitions = transitions;
        this.events = events;
        this.clock = clock;
    }

    public Observation observe(long paymentId, Command command, UUID attemptId) {
        var rows = db.queryForList("""
                SELECT b.id,b.occupancy_id FROM bookings b JOIN payments p ON p.booking_id=b.id
                WHERE p.id=? AND b.customer_id=?
                """, paymentId, users.requireUserId());
        if (rows.isEmpty()) throw new ResourceNotFoundException("Payment not found");
        var row = rows.getFirst();
        // Legacy payments without canonical occupancy can never apply a callback.
        if (attemptId == null && row.get("occupancy_id") == null) return observations.observe(paymentId, command);
        return process((Long)row.get("id"), paymentId, attemptId, command);
    }

    public Observation checkout(long bookingId, Command command) {
        return process(bookingId, null, null, command);
    }

    private Observation process(long bookingId, Long paymentId, UUID attemptId, Command command) {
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
            require(paymentId == null, "MOCK_PAYMENT_REQUIRED");
            requireOpen(booking);
            payment = payments.saveAndFlush(Payment.create(booking, amount, PaymentMethod.MOCK, "MOCK-" + UUID.randomUUID()));
        } else {
            payment = existing.getFirst();
            require(paymentId == null || paymentId.equals(payment.getId()), "MOCK_PAYMENT_REQUIRED");
            require(payment.getMethod() == PaymentMethod.MOCK && payment.getProvider() == PaymentProvider.MOCK
                    && payment.getBooking().getId().equals(bookingId), "MOCK_PAYMENT_REQUIRED");
            require(payment.getAmount().compareTo(amount) == 0, "MOCK_AMOUNT_INVALID");
        }

        if (attemptId != null) return callback(booking, payment, attemptId, command);
        boolean pending = payment.getStatus() == PaymentStatus.PENDING;
        require(pending || payment.getStatus() == PaymentStatus.PAID, "MOCK_PAYMENT_NOT_OPEN");
        var claim = pending && booking.getStatus() == BookingStatus.PENDING_PAYMENT
                ? boundary.validateAndLockOccupancy(booking, false) : null;
        var evidence = observations.observe(payment.getId(), command);
        if (!pending) {
            require(evidence.outcome() != Outcome.SUCCESS || "NEEDS_REVIEW".equals(evidence.effectStatus())
                    || ("APPLIED".equals(evidence.effectStatus())
                    && transactionId(evidence).equals(payment.getProviderTransactionId())), "MOCK_EFFECT_INCONSISTENT");
            return evidence;
        }

        var now = clock.instant();
        if (claim != null) expiry.expireLocked(booking, claim, now);
        if (evidence.outcome() != Outcome.SUCCESS) return evidence;
        // BD-02 remains evidence-only while open. Re-delivery after closure settles the existing charge.
        if (paymentId != null && booking.getStatus() == BookingStatus.PENDING_PAYMENT) return evidence;
        require(!evidence.observedAt().isAfter(now.plusNanos(500)) && "NOT_APPLIED".equals(evidence.effectStatus()), "MOCK_EFFECT_INCONSISTENT");
        db.update("""
                INSERT INTO mock_payment_completions(event_id,attempt_id,payment_id,booking_id,applied_at)
                VALUES (?,?,?,?,?)
                """, evidence.eventId(), evidence.attemptId(), payment.getId(), bookingId, Timestamp.from(now));
        apply(booking, payment, evidence, now);
        return observations.list(payment.getId()).getLast();
    }

    private Observation callback(Booking booking, Payment payment, UUID attemptId, Command command) {
        require(command.retryOf() == null, "MOCK_RETRY_INVALID");
        long id = payment.getId();
        var attempts = observations.list(id);
        var original = attempts.stream().filter(a -> a.attemptId().equals(attemptId)).findFirst()
                .orElseThrow(() -> new BusinessException("MOCK_ATTEMPT_UNKNOWN", "Unknown attempt", HttpStatus.CONFLICT));
        require(attempts.stream().noneMatch(a -> a.commandKey().equals(command.commandKey())), "MOCK_COMMAND_CONFLICT");
        Observation replay = null;
        for (var prior : observations.callbacks(id)) {
            if (prior.commandKey().equals(command.commandKey())) {
                require(prior.attemptId().equals(attemptId) && prior.outcome() == command.outcome(), "MOCK_COMMAND_CONFLICT");
                replay = prior;
                break;
            }
        }
        boolean paid = payment.getStatus() == PaymentStatus.PAID;
        require(paid || payment.getStatus() == PaymentStatus.PENDING, "MOCK_PAYMENT_NOT_OPEN");
        var claim = !paid && booking.getStatus() == BookingStatus.PENDING_PAYMENT
                ? boundary.validateAndLockOccupancy(booking, false) : null;
        var now = clock.instant();
        if (claim != null) expiry.expireLocked(booking, claim, now);

        if (replay != null) return replay;
        require(!original.observedAt().isAfter(now.plusNanos(500)), "MOCK_EFFECT_INCONSISTENT");
        String effect = "NOT_APPLIED";
        if (command.outcome() == Outcome.SUCCESS) {
            if (paid) {
                refunds.previewUsed(booking.getId(), id); // Revalidate immutable paid provenance.
                effect = transactionId(original).equals(payment.getProviderTransactionId())
                        ? "ALREADY_APPLIED" : "NEEDS_REVIEW";
            } else effect = "APPLIED";
        }
        db.update("""
                INSERT INTO mock_payment_callbacks(event_id,attempt_id,payment_id,booking_id,command_key,
                                                   outcome,effect_status,observed_at)
                VALUES (?,?,?,?,?,?,?,?)
                """, UUID.randomUUID(),attemptId,id,booking.getId(),command.commandKey(),
                command.outcome().name(),effect,Timestamp.from(now));
        var receipt = observations.callbacks(id).getLast();
        if ("APPLIED".equals(effect)) apply(booking, payment, receipt, now);
        return receipt;
    }

    private void apply(Booking booking, Payment payment, Observation evidence, Instant now) {
        long bookingId = booking.getId();
        require(evidence.bookingId() == bookingId && evidence.paymentId() == payment.getId()
                && evidence.outcome() == Outcome.SUCCESS && evidence.amount().compareTo(payment.getAmount()) == 0
                && "VND".equals(evidence.currency()) && "MOCK".equals(evidence.provenance()), "MOCK_EFFECT_INCONSISTENT");
        payment.markPaid(transactionId(evidence), now);
        payments.saveAndFlush(payment);
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            transitions.executeAt(booking, new BookingTransitionCommand(BookingStatus.CONFIRMED,
                    BookingTransitionActor.SYSTEM, BookingTransitionSource.MOCK_PAYMENT_SUCCESS, null,
                    "MOCK_ONLINE_PAYMENT_CONFIRMED", "MOCK-EVENT-" + evidence.eventId()),
                    new BookingTransitionFacts(false, true, false, true), now);
        } else {
            require(booking.getStatus() == BookingStatus.EXPIRED || booking.getStatus() == BookingStatus.CANCELLED,
                    "MOCK_EFFECT_INCONSISTENT");
            refunds.reserve(bookingId, payment.getId(), payment.getAmount().longValueExact(),
                    "LATE-" + evidence.eventId());
        }
        events.publishEvent(new PaymentStatusChangedEvent(payment.getId(), bookingId, booking.getCustomer().getId(),
                booking.getField().getStadium().getOwner().getId(), PaymentStatus.PENDING, PaymentStatus.PAID));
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
