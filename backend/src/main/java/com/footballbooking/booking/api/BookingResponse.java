package com.footballbooking.booking.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.RefundStatus;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingPricingMode;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.SnapshotProvenance;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.domain.PaymentStatus;

public record BookingResponse(
		Long id,
		String bookingCode,
		Long customerId,
		Long fieldId,
		LocalDate bookingDate,
		LocalTime startTime,
		LocalTime endTime,
		Instant startAt,
		Instant endAt,
		Instant expiresAt,
		SnapshotProvenance temporalSnapshotProvenance,
		String temporalSnapshotDerivationRule,
		Integer temporalSnapshotDerivationVersion,
		BigDecimal unitPrice,
		BigDecimal totalPrice,
		BookingPricingMode pricingMode,
		Long slotTemplateId,
		Integer durationMinutes,
		BigDecimal fixedSlotPrice,
		BigDecimal bookingPrice,
		BigDecimal grossAmount,
		String currency,
		SnapshotProvenance financialSnapshotProvenance,
		String financialSnapshotDerivationRule,
		Integer financialSnapshotDerivationVersion,
		SnapshotProvenance cancellationPolicySnapshotProvenance,
		String cancellationPolicySnapshotDerivationRule,
		Integer cancellationPolicySnapshotDerivationVersion,
		CancellationPolicySnapshotResponse cancellationPolicySnapshot,
		OccupancySourceType source,
		BookingStatus status,
		String contactName,
		String contactPhone,
		String notes,
		Instant completedAt,
		Instant cancelledAt,
		Instant createdAt,
		Instant updatedAt,
		OwnerActions ownerActions,
		Instant serverTime,
		Set<Action> allowedActions,
		PaymentSummary paymentSummary) {

	public enum Action { MOCK_CHECKOUT, CANCEL, MARK_PAID, COMPLETE, VNPAY }
	public record RefundSummary(Long id, BigDecimal amount, RefundStatus status) {}
	public record PaymentSummary(PaymentMethod method, PaymentStatus status, BigDecimal amount,
			List<RefundSummary> refunds) {}

	public record OwnerActions(PaymentStatus paymentStatus, boolean cancel, boolean markPaid, boolean complete) {}

	public static BookingResponse from(Booking booking) {
		return from(booking, null, null, null, null);
	}

	public static BookingResponse from(Booking booking, OwnerActions actions, Instant serverTime,
			Set<Action> allowedActions, PaymentSummary paymentSummary) {
		var financialSnapshot = booking.getFinancialSnapshot();
		var temporalSnapshot = booking.getTemporalSnapshot();
		return new BookingResponse(
				booking.getId(),
				booking.getBookingCode(),
				booking.getCustomer().getId(),
				booking.getField().getId(),
				booking.getBookingDate(),
				booking.getStartTime(),
				booking.getEndTime(),
				temporalSnapshot.getStartAt(),
				temporalSnapshot.getEndAt(),
				temporalSnapshot.getExpiresAt(),
				temporalSnapshot.getProvenance(),
				temporalSnapshot.getDerivationRule(),
				temporalSnapshot.getDerivationVersion(),
				booking.getUnitPrice(),
				booking.getTotalPrice(),
				booking.getPricingMode(),
				booking.getSlotTemplate() == null ? null : booking.getSlotTemplate().getId(),
				booking.getSlotDurationMinutes(),
				booking.getFixedSlotPrice(),
				financialSnapshot.getBookingPrice(),
				financialSnapshot.getGrossAmount(),
				financialSnapshot.getCurrency(),
				financialSnapshot.getProvenance(),
				financialSnapshot.getDerivationRule(),
				financialSnapshot.getDerivationVersion(),
				booking.getCancellationPolicySnapshotProvenance(),
				booking.getCancellationPolicySnapshotDerivationRule(),
				booking.getCancellationPolicySnapshotDerivationVersion(),
				CancellationPolicySnapshotResponse.from(booking.getCancellationPolicySnapshot()),
				booking.getOccupancyReference() == null
						? null
						: booking.getOccupancyReference().getSourceType(),
				booking.getStatus(),
				booking.getContactName(),
				booking.getContactPhone(),
				booking.getNotes(),
				booking.getCompletedAt(),
				booking.getCancelledAt(),
				booking.getCreatedAt(),
				booking.getUpdatedAt(), actions, serverTime, allowedActions, paymentSummary);
	}
}
