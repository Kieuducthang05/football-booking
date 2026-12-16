package com.footballbooking.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.BookingResponse.OwnerActions;
import com.footballbooking.booking.application.BookingCompletionBoundary;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.api.MarkCashPaidRequest;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;

@Service
public class CashCollectionService {
    private final JdbcTemplate jdbc;
    private final BookingCompletionBoundary boundary;
    private final PaymentRepository payments;
    private final CurrentUserProvider users;
    private final Clock clock;

    public CashCollectionService(JdbcTemplate jdbc, BookingCompletionBoundary boundary,
            PaymentRepository payments, CurrentUserProvider users, Clock clock) {
        this.jdbc = jdbc;
        this.boundary = boundary;
        this.payments = payments;
        this.users = users;
        this.clock = clock;
    }

    record Result(Payment payment, boolean applied) {}

    // Called only for the authenticated stadium owner's detail projection.
    public OwnerActions actions(Booking booking) {
        if (booking.getOccupancyReference() == null) return null;
        var rows = payments.findAllByBookingIdOrderByCreatedAtDescIdDesc(booking.getId());
        if (rows.size() != 1) return null;
        var payment = rows.getFirst();
        var now = clock.instant();
        boolean cancellable = confirmed(booking) && booking.getStartAt() != null
                && now.isBefore(booking.getStartAt()) && booking.getCancellationPolicySnapshot() != null;
        if (!offline(booking) || !cash(rows)) {
            boolean onlinePaid = booking.getOccupancyReference().getSourceType() == OccupancySourceType.ONLINE_BOOKING
                    && payment.getMethod() == PaymentMethod.MOCK && payment.getStatus() == PaymentStatus.PAID;
            return new OwnerActions(null, cancellable && onlinePaid, false, false);
        }
        var status = payment.getStatus();
        return new OwnerActions(status, cancellable && (status == PaymentStatus.UNPAID || status == PaymentStatus.PAID),
                payable(booking, payment, now),
                confirmed(booking) && !now.isBefore(booking.getEndAt()));
    }

    // The old no-body route has one deterministic command per payment.
    @Transactional(propagation=Propagation.MANDATORY)
    public Result collectByPayment(long paymentId) {
        var ids = jdbc.queryForList("SELECT booking_id FROM payments WHERE id=?", Long.class, paymentId);
        if (ids.isEmpty()) throw new ResourceNotFoundException("Payment not found");
        return collect(ids.getFirst(), paymentId, new MarkCashPaidRequest(
                "payment:" + paymentId, "Owner confirmed cash collection", "PAYMENT-" + paymentId));
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public Result collectByBooking(long bookingId, MarkCashPaidRequest request) {
        return collect(bookingId, null, request);
    }

    private Result collect(long bookingId, Long expectedPayment, MarkCashPaidRequest request) {
        long actor = users.requireUserId();
        Booking booking = boundary.lock(bookingId, actor);
        var rows = payments.findAllByBookingIdAndStatusInForUpdate(bookingId, EnumSet.allOf(PaymentStatus.class));
        if (!offline(booking) || !cash(rows)
                || (expectedPayment != null && !expectedPayment.equals(rows.getFirst().getId()))) {
            throw new BusinessException("PAYMENT_METHOD_NOT_CASH", "Expected one offline cash obligation");
        }
        Payment payment = rows.getFirst();
        var reason = request.reason().strip();
        var reference = request.reference().strip();
        // Replay after cancellation/completion must not require an active occupancy or touch refund state.
        var matches = jdbc.queryForList("""
                SELECT payment_id=? AND actor_id=? AND command_key=? AND reason=? AND reference=?
                    AND amount=? AND paid_at=? FROM cash_collections WHERE booking_id=?
                """, Boolean.class, payment.getId(), actor, request.commandKey(), reason, reference,
                payment.getAmount(), payment.getPaidAt() == null ? null : java.sql.Timestamp.from(payment.getPaidAt()), bookingId);
        if (!matches.isEmpty()) {
            if (!Boolean.TRUE.equals(matches.getFirst()) || payment.getStatus() != PaymentStatus.PAID) {
                throw new BusinessException("CASH_COLLECTION_CONFLICT", "Cash receipt already recorded");
            }
            return new Result(payment, false);
        }
        if (!confirmed(booking)) throw notPayable();
        var claim = boundary.validateAndLockOccupancy(booking, false);
        Instant now = clock.instant();
        if (now.isBefore(claim.getCreatedAt())) {
            if (now.plusNanos(500).isBefore(claim.getCreatedAt())) throw notPayable();
            now = claim.getCreatedAt(); // PostgreSQL timestamp rounding
        }
        if (!payable(booking, payment, now)) throw notPayable();
        // Persist and return the same precision, including at endAt minus one nanosecond.
        now = now.truncatedTo(ChronoUnit.MICROS);
        payment.markPaid(null, now);
        payments.flush();
        jdbc.update("""
                INSERT INTO cash_collections(booking_id,payment_id,actor_id,command_key,reason,reference,amount,paid_at)
                VALUES(?,?,?,?,?,?,?,?)
                """, bookingId, payment.getId(), actor, request.commandKey(), reason, reference,
                payment.getAmount(), java.sql.Timestamp.from(now));
        return new Result(payment, true);
    }

    private static boolean offline(Booking booking) {
        return booking.getOccupancyReference() != null
                && booking.getOccupancyReference().getSourceType() == OccupancySourceType.OFFLINE_BOOKING;
    }

    private static boolean cash(List<Payment> rows) {
        return rows.size() == 1 && rows.getFirst().getMethod() == PaymentMethod.CASH
                && rows.getFirst().getProvider() == null;
    }

    private static boolean confirmed(Booking booking) {
        return booking.getStatus() == BookingStatus.CONFIRMED
                && booking.getTemporalSnapshot() != null && booking.getTemporalSnapshot().isAuthoritative()
                && booking.getEndAt() != null;
    }

    private static boolean payable(Booking booking, Payment payment, Instant now) {
        return confirmed(booking) && now.isBefore(booking.getEndAt())
                && payment.getStatus() == PaymentStatus.UNPAID && payment.getPaidAt() == null
                && payment.getProviderTransactionId() == null && booking.hasAuthoritativeFinancialSnapshot()
                && "VND".equals(booking.getFinancialSnapshot().getCurrency())
                && payment.getAmount().compareTo(booking.getFinancialSnapshot().getGrossAmount()) == 0;
    }

    private static BusinessException notPayable() {
        return new BusinessException("BOOKING_NOT_PAYABLE", "Expected unpaid confirmed cash booking before endAt");
    }
}
