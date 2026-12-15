package com.footballbooking.booking.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;

import com.footballbooking.booking.api.BookingResponse;
import com.footballbooking.booking.domain.*;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.demo.DemoRefundStore;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.domain.*;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
@Transactional
public class DemoCancellationService {
    public static final String ERRORS = """
        400 invalid payload, 401 login required, 403 wrong role, 404 foreign booking.
        In demo send the optional Cancellation-Preview header from GET cancellation-preview.
        409 CANCEL_PREVIEW_CHANGED, CANCEL_STARTED, CANCEL_NOT_ALLOWED, CANCELLATION_POLICY_REQUIRED,
        CANCEL_PAYMENT_INVALID, REFUND_PAID_SOURCE_INVALID, CANCEL_REPLAY_CONFLICT or inconsistent occupancy.
        Same booking, actor and reason replay the committed cancellation.
        """;
    private final JdbcTemplate db;
    private final CurrentUserProvider users;
    private final BookingCompletionBoundary boundary;
    private final PaymentRepository payments;
    private final DemoRefundStore refunds;
    private final BookingTransitionService transitions;
    private final Clock clock;

    public DemoCancellationService(JdbcTemplate db, CurrentUserProvider users, BookingCompletionBoundary boundary,
            PaymentRepository payments, DemoRefundStore refunds, BookingTransitionService transitions, Clock clock) {
        this.db = db;
        this.users = users;
        this.boundary = boundary;
        this.payments = payments;
        this.refunds = refunds;
        this.transitions = transitions;
        this.clock = clock;
    }

    public record Preview(BookingStatus status, PaymentMethod method, long paidAmount, Long cutoffMinutes,
            BigDecimal refundPercentage, long entitlement, long newRefund, String currency, String token) {}
    private record Locked(Booking booking, Payment payment, boolean owner, long used) {
        boolean paid() { return payment != null && payment.getStatus() == PaymentStatus.PAID; }
    }

    public Preview preview(long id, boolean owner) {
        Booking booking = lock(id, owner);
        Locked locked = lockPayment(booking, owner);
        var occupancy = boundary.validateAndLockOccupancy(booking, false);
        return quote(locked, decisionTime(occupancy.getCreatedAt()));
    }

    // Only the owner route supplies a (validated) reason. Customer identity always comes from the session.
    public BookingResponse cancel(long id, String ownerReason, String expected) {
        boolean owner = ownerReason != null;
        Booking booking = lock(id, owner);
        var command = new BookingTransitionCommand(BookingStatus.CANCELLED,
                owner ? BookingTransitionActor.OWNER : BookingTransitionActor.CUSTOMER,
                owner ? BookingTransitionSource.OWNER_CANCEL : BookingTransitionSource.CUSTOMER_CANCEL,
                owner ? booking.getField().getStadium().getOwner() : booking.getCustomer(),
                owner ? ownerReason : "CUSTOMER_CANCEL", "CANCEL-" + id);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            require(!db.queryForList("""
                    SELECT id FROM booking_status_history WHERE booking_id=? AND new_status='CANCELLED'
                    AND changed_by=? AND transition_source=? AND reason=? AND correlation_id=?
                    """, id, users.requireUserId(), command.source().name(), command.reason(),
                    command.correlationId()).isEmpty(), "CANCEL_REPLAY_CONFLICT");
            return BookingResponse.from(booking);
        }
        Locked locked = lockPayment(booking, owner);
        Preview proposed = quote(locked, clock.instant());
        require(expected == null || proposed.token().equals(expected), "CANCEL_PREVIEW_CHANGED");
        if (locked.paid()) {
            refunds.reserve(id, locked.payment().getId(), proposed.entitlement(), command.correlationId());
        }
        var occupancy = boundary.validateAndLockOccupancy(booking, false);
        Instant now = decisionTime(occupancy.getCreatedAt());
        // Waiting for the claim may have crossed a cutoff. Roll back even the provisional intent.
        require(proposed.equals(quote(locked, now)), "CANCEL_PREVIEW_CHANGED");
        var facts = new BookingTransitionFacts(false, locked.paid(), proposed.method() == PaymentMethod.CASH);
        Booking saved = transitions.executeAt(booking, command, facts, now);
        boundary.release(occupancy, saved, command);
        return BookingResponse.from(saved);
    }

    private Instant decisionTime(Instant createdAt) {
        Instant now = clock.instant();
        if (!now.isBefore(createdAt)) return now;
        // PostgreSQL rounds a TIMESTAMPTZ to microseconds. The same frozen Clock
        // can read up to half a microsecond earlier than the persisted claim.
        require(!now.plusNanos(500).isBefore(createdAt), "BOOKING_TIME_REQUIRES_REVIEW");
        return createdAt;
    }

    private Booking lock(long id, boolean owner) {
        Long actor = users.requireUserId();
        if (!owner && db.queryForList("SELECT id FROM bookings WHERE id=? AND customer_id=?", id, actor).isEmpty())
            throw new ResourceNotFoundException("Booking not found");
        Booking booking = boundary.lock(id, owner ? actor : null);
        if (owner) {
            if (db.queryForList("""
                    SELECT f.id FROM fields f JOIN stadiums s ON s.id=f.stadium_id
                    WHERE f.id=? AND s.owner_id=? FOR SHARE OF f,s
                    """, booking.getField().getId(), actor).isEmpty())
                throw new ResourceNotFoundException("Booking not found");
        } else if (!actor.equals(booking.getCustomer().getId())) {
            throw new ResourceNotFoundException("Booking not found");
        }
        return booking;
    }

    private Locked lockPayment(Booking booking, boolean owner) {
        boolean pending = booking.getStatus() == BookingStatus.PENDING_PAYMENT;
        require((pending && !owner || booking.getStatus() == BookingStatus.CONFIRMED)
                && booking.getPricingMode() == BookingPricingMode.FIXED_SLOT
                && booking.getOccupancyReference() != null, "CANCEL_NOT_ALLOWED");
        var source = booking.getOccupancyReference().getSourceType();
        var rows = payments.findAllByBookingIdAndStatusInForUpdate(booking.getId(), EnumSet.allOf(PaymentStatus.class));
        require(rows.size() <= 1, "CANCEL_PAYMENT_INVALID");
        Payment payment = rows.isEmpty() ? null : rows.getFirst();
        if (pending) {
            require(source == OccupancySourceType.ONLINE_BOOKING && (payment == null
                    || payment.getMethod() == PaymentMethod.MOCK && payment.getStatus() == PaymentStatus.PENDING),
                    "CANCEL_PAYMENT_INVALID");
        } else {
            require(booking.getCancellationPolicySnapshot() != null, "CANCELLATION_POLICY_REQUIRED");
            require(payment != null && (source == OccupancySourceType.ONLINE_BOOKING
                    && payment.getMethod() == PaymentMethod.MOCK && payment.getStatus() == PaymentStatus.PAID
                    || source == OccupancySourceType.OFFLINE_BOOKING && payment.getMethod() == PaymentMethod.CASH
                    && (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.UNPAID)),
                    "CANCEL_PAYMENT_INVALID");
        }
        long used = payment != null && payment.getStatus() == PaymentStatus.PAID
                ? refunds.previewUsed(booking.getId(), payment.getId()) : 0;
        return new Locked(booking, payment, owner, used);
    }

    private Preview quote(Locked locked, Instant now) {
        Booking booking = locked.booking();
        require(booking.getTemporalSnapshot() != null && booking.getTemporalSnapshot().isAuthoritative()
                && booking.getStartAt() != null, "BOOKING_TIME_REQUIRES_REVIEW");
        require(now.isBefore(booking.getStartAt()), "CANCEL_STARTED");
        long paid = locked.paid() ? locked.payment().getAmount().longValueExact() : 0;
        BigDecimal percent = BigDecimal.ZERO;
        Long cutoff = null;
        if (locked.owner()) {
            percent = BigDecimal.valueOf(100);
        } else if (booking.getStatus() == BookingStatus.CONFIRMED) {
            long remaining = Duration.between(now, booking.getStartAt()).toMinutes();
            var tier = booking.getCancellationPolicySnapshot().tiers().stream()
                    .filter(t -> t.getCutoffMinutes() <= remaining)
                    .max(Comparator.comparingLong(CancellationPolicyTierSnapshot::getCutoffMinutes))
                    .orElseThrow(() -> new BusinessException("CANCELLATION_POLICY_REQUIRED", "Missing cancellation tier"));
            cutoff = tier.getCutoffMinutes();
            percent = tier.getRefundPercentage();
        }
        long target = BigDecimal.valueOf(paid).multiply(percent).movePointLeft(2)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
        var method = locked.payment() == null ? null : locked.payment().getMethod();
        String identity = booking.getId() + ":" + locked.owner() + ":" + booking.getStatus() + ":" + method
                + ":" + paid + ":" + cutoff + ":" + percent + ":" + locked.used();
        return new Preview(booking.getStatus(), method, paid, cutoff, percent, target,
                Math.max(0, target - locked.used()), "VND",
                UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString());
    }

    private static void require(boolean condition, String code) {
        if (!condition) throw new BusinessException(code, code);
    }
}
