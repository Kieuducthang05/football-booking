package com.footballbooking.booking.application;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;

import com.footballbooking.booking.domain.*;
import com.footballbooking.occupancy.domain.FieldSlotOccupancy;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.domain.*;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
@Transactional(propagation=Propagation.MANDATORY)
public class DemoExpiry {
    private final BookingCompletionBoundary boundary;
    private final PaymentRepository payments;
    private final BookingTransitionService transitions;
    private final Clock clock;
    private final JdbcTemplate db;

    public DemoExpiry(BookingCompletionBoundary boundary, PaymentRepository payments,
            BookingTransitionService transitions, Clock clock, JdbcTemplate db) {
        this.db = db;
        this.boundary = boundary;
        this.payments = payments;
        this.transitions = transitions;
        this.clock = clock;
    }

    public boolean expire(long id, int failures) {
        Booking booking = boundary.lock(id, null);
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) return false;
        // Ignore stale scans if another worker already recorded a failure and moved the due time.
        if (db.queryForObject("""
                SELECT coalesce((SELECT failures FROM booking_expiry_retries WHERE booking_id=?),0)
                """, Integer.class, id) != failures) return false;
        var rows = payments.findAllByBookingIdAndStatusInForUpdate(id, EnumSet.allOf(PaymentStatus.class));
        if (rows.stream().anyMatch(p -> p.getStatus() == PaymentStatus.PAID)) return false;
        if (rows.stream().anyMatch(p -> p.getMethod() != PaymentMethod.MOCK
                || p.getProvider() != PaymentProvider.MOCK)) return false;
        var claim = boundary.validateAndLockOccupancy(booking, false);
        return expireLocked(booking, claim, clock.instant());
    }

    // Both callers already hold day, booking, all payment and active claim locks.
    boolean expireLocked(Booking booking, FieldSlotOccupancy claim, Instant now) {
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT || booking.getExpiresAt() == null
                || now.isBefore(booking.getExpiresAt())) return false;
        if (booking.getPricingMode() != BookingPricingMode.FIXED_SLOT
                || booking.getTemporalSnapshotProvenance() != SnapshotProvenance.NATIVE
                || !booking.getCreatedAt().plus(BookingTemporalSnapshot.ONLINE_HOLD_DURATION).equals(booking.getExpiresAt())
                || booking.getOccupancyReference().getSourceType() != OccupancySourceType.ONLINE_BOOKING)
            throw new IllegalStateException("Invalid expiry source");
        var command = new BookingTransitionCommand(BookingStatus.EXPIRED, BookingTransitionActor.SYSTEM,
                BookingTransitionSource.PAYMENT_EXPIRATION, null, "PAYMENT_WINDOW_EXPIRED", "EXPIRY-" + booking.getId());
        transitions.executeAt(booking, command, new BookingTransitionFacts(false, false, false), now);
        boundary.releaseAt(claim, booking, command, now);
        db.update("DELETE FROM booking_expiry_retries WHERE booking_id=?",booking.getId());
        return true;
    }
}
