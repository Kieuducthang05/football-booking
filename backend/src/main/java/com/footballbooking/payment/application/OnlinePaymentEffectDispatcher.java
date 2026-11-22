package com.footballbooking.payment.application;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore;

@Service
public class OnlinePaymentEffectDispatcher {
	private static final Logger log = LoggerFactory.getLogger(OnlinePaymentEffectDispatcher.class);
	private final OnlinePaymentEffectService effects;
	private final ProviderEventEvidenceStore evidence;
	private final Clock clock;

	public OnlinePaymentEffectDispatcher(OnlinePaymentEffectService effects, ProviderEventEvidenceStore evidence, Clock clock) {
		this.effects = effects; this.evidence = evidence; this.clock = clock;
	}

	public OnlinePaymentEffectService.Outcome process(UUID eventId) {
		try {
			return effects.apply(eventId);
		}
		catch (RuntimeException exception) {
			// No raw payload, provider reference, credential or exception message in diagnostics.
			String code = exception instanceof BusinessException business
					? business.getCode() : "ONLINE_EFFECT_TRANSACTION_FAILED";
			log.warn("Online payment effect incomplete: eventId={} code={}", eventId, code);
			evidence.recordEffectFailure(eventId, clock.instant(), code);
			return OnlinePaymentEffectService.Outcome.FAILED;
		}
	}
}
