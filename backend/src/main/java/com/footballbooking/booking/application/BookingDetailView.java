package com.footballbooking.booking.application;

import java.time.Clock;
import java.util.EnumSet;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import com.footballbooking.booking.api.BookingResponse;
import com.footballbooking.booking.api.BookingResponse.Action;
import com.footballbooking.booking.api.BookingResponse.PaymentSummary;
import com.footballbooking.booking.api.BookingResponse.RefundSummary;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingPricingMode;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.demo.CapabilitiesController;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.application.CashCollectionService;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;

/** Read hints after the caller's ownership check. Commands still lock and revalidate. */
@Component
class BookingDetailView {
    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final CashCollectionService collections;
    private final Clock clock;
    private final Environment environment;

    BookingDetailView(PaymentRepository payments, RefundRepository refunds, CashCollectionService collections,
            Clock clock, Environment environment) {
        this.payments = payments;
        this.refunds = refunds;
        this.collections = collections;
        this.clock = clock;
        this.environment = environment;
    }

    BookingResponse forCustomer(Booking booking) { return detail(booking, false); }
    BookingResponse forOwner(Booking booking) { return detail(booking, true); }

    private BookingResponse detail(Booking booking, boolean owner) {
        var rows = payments.findAllByBookingIdOrderByCreatedAtDescIdDesc(booking.getId());
        var payment = rows.isEmpty() ? null : rows.getFirst();
        var summary = payment == null ? null : new PaymentSummary(payment.getMethod(), payment.getStatus(),
                payment.getAmount(), refunds.findAllByPaymentIdOrderByCreatedAtDescIdDesc(payment.getId())
                        .stream().map(r -> new RefundSummary(r.getId(), r.getAmount(), r.getStatus())).toList());
        var now = clock.instant();
        var capabilities = CapabilitiesController.current(environment);
        var actions = EnumSet.noneOf(Action.class);
        var flags = collections.actions(booking, rows, now);
        var status = booking.getStatus();
        boolean pending = status == BookingStatus.PENDING_PAYMENT;
        boolean fixed = booking.getPricingMode() == BookingPricingMode.FIXED_SLOT;
        boolean online = booking.getOccupancyReference() != null
                && booking.getOccupancyReference().getSourceType() == OccupancySourceType.ONLINE_BOOKING;
        boolean open = booking.getExpiresAt() != null && now.isBefore(booking.getExpiresAt());
        if (fixed && flags != null) {
            if (capabilities.bookingCancellation() && flags.cancel()) actions.add(Action.CANCEL);
            if (owner && flags.markPaid()) actions.add(Action.MARK_PAID);
            if (owner && flags.complete()) actions.add(Action.COMPLETE);
        }
        if (!owner && fixed && pending && online && booking.getTemporalSnapshot().isAuthoritative()
                && (payment == null || rows.size() == 1 && payment.getMethod() == PaymentMethod.MOCK
                    && payment.getStatus() == PaymentStatus.PENDING)) {
            if (open && capabilities.mockCheckout() && booking.getCancellationPolicySnapshot() != null
                    && booking.hasAuthoritativeFinancialSnapshot() && "VND".equals(booking.getFinancialSnapshot().getCurrency())
                    && booking.getFinancialSnapshot().getGrossAmount().signum() > 0
                    && (payment == null || payment.getProvider() == PaymentProvider.MOCK
                        && payment.getAmount().compareTo(booking.getFinancialSnapshot().getGrossAmount()) == 0)) {
                actions.add(Action.MOCK_CHECKOUT);
            }
            if (capabilities.bookingCancellation() && booking.getStartAt() != null
                    && now.isBefore(booking.getStartAt())) actions.add(Action.CANCEL);
        }
        if (!owner && "VNPAY".equals(capabilities.paymentMode()) && (!fixed || online && pending && open)
                && (pending || status == BookingStatus.PENDING_CONFIRMATION || status == BookingStatus.CONFIRMED)) {
            actions.add(Action.VNPAY);
        }
        if (!owner && !fixed && pending && !capabilities.bookingCancellation()) actions.add(Action.CANCEL);
        return BookingResponse.from(booking, owner ? flags : null, now, actions, summary);
    }
}
