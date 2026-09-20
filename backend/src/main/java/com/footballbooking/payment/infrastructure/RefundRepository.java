package com.footballbooking.payment.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.payment.domain.Refund;

import jakarta.persistence.LockModeType;

public interface RefundRepository extends JpaRepository<Refund, Long> {

	List<Refund> findAllByPaymentIdOrderByCreatedAtDescIdDesc(Long paymentId);

	Optional<Refund> findByAttemptReference(String attemptReference);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select refund from Refund refund where refund.id = :id")
	Optional<Refund> findByIdForUpdate(@Param("id") Long id);
}
