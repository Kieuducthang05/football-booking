package com.footballbooking.payment.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.payment.domain.PaymentAttempt;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

	Optional<PaymentAttempt> findByAttemptId(UUID attemptId);

	@Query("""
			select attempt
			from PaymentAttempt attempt
			join fetch attempt.payment payment
			join fetch payment.booking booking
			where attempt.provider = com.footballbooking.payment.domain.PaymentProvider.VNPAY
			  and attempt.merchantTransactionReference = :reference
			""")
	Optional<PaymentAttempt> findVnPayByMerchantTransactionReference(
			@Param("reference") String reference);

	Optional<PaymentAttempt> findFirstByPaymentIdOrderByCreatedAtDescIdDesc(Long paymentId);
}
