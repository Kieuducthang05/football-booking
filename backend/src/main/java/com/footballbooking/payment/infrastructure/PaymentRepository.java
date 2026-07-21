package com.footballbooking.payment.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;

import jakarta.persistence.LockModeType;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByPaymentReference(String paymentReference);

	Optional<Payment> findByIdAndBookingCustomerId(Long id, Long customerId);

	List<Payment> findAllByBookingIdOrderByCreatedAtDescIdDesc(Long bookingId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select payment from Payment payment where payment.id = :id")
	Optional<Payment> findByIdForUpdate(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select payment
			from Payment payment
			where payment.booking.id = :bookingId
			  and payment.status in :statuses
			order by payment.id
			""")
	List<Payment> findAllByBookingIdAndStatusInForUpdate(
			@Param("bookingId") Long bookingId,
			@Param("statuses") Collection<PaymentStatus> statuses);

	boolean existsByProviderAndProviderTransactionIdAndIdNot(
			PaymentProvider provider,
			String providerTransactionId,
			Long id);
}
