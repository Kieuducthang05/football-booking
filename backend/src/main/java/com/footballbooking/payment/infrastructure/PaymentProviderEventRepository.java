package com.footballbooking.payment.infrastructure;

import java.util.List;
import java.util.UUID;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import com.footballbooking.payment.domain.PaymentProviderEvent;

public interface PaymentProviderEventRepository extends JpaRepository<PaymentProviderEvent, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select event from PaymentProviderEvent event where event.eventId = :id")
	Optional<PaymentProviderEvent> findByIdForUpdate(@Param("id") UUID id);

	List<PaymentProviderEvent> findAllByAttemptIdOrderByFirstReceivedAtAscEventIdAsc(Long attemptId);
}
