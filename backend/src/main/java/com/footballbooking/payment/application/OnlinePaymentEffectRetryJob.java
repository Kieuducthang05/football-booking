package com.footballbooking.payment.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Only replays persisted trusted evidence, without a provider query or new trust model. */
@Component
public class OnlinePaymentEffectRetryJob {
	private final JdbcTemplate jdbc;
	private final OnlinePaymentEffectDispatcher dispatcher;
	private final Clock clock;

	public OnlinePaymentEffectRetryJob(JdbcTemplate jdbc, OnlinePaymentEffectDispatcher dispatcher, Clock clock) {
		this.jdbc = jdbc; this.dispatcher = dispatcher; this.clock = clock;
	}

	@Scheduled(fixedDelayString = "${app.payment.online-effect-retry-delay-ms:60000}",
			initialDelayString = "${app.payment.online-effect-retry-delay-ms:60000}")
	public void retryPending() {
		// No event lock before aggregate locks. Concurrent workers use the same atomic processor.
		var ids = jdbc.query("""
				SELECT event_id FROM payment_provider_events
				WHERE effect_status = 'PENDING_S2_03' AND verification_status = 'VERIFIED'
				AND signature_verified AND normalized_result = 'SUCCESS'
				AND (last_effect_attempt_at IS NULL OR last_effect_attempt_at <= ?)
				ORDER BY last_effect_attempt_at NULLS FIRST, first_received_at, event_id LIMIT 100
				""", (rs, n) -> rs.getObject(1, UUID.class), Timestamp.from(clock.instant().minusSeconds(60)));
		for (UUID id : ids) dispatcher.process(id);
	}
}
