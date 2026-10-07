package com.footballbooking.payment.infrastructure;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.payment.domain.PaymentProviderEvent;

public interface PaymentProviderEventRepository extends JpaRepository<PaymentProviderEvent, UUID> {

	List<PaymentProviderEvent> findAllByAttemptIdOrderByFirstReceivedAtAscEventIdAsc(Long attemptId);
}
