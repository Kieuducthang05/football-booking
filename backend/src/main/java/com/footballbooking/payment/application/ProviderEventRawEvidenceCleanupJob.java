package com.footballbooking.payment.application;

import java.time.Clock;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore;

@Component
public class ProviderEventRawEvidenceCleanupJob {

	private final ProviderEventEvidenceStore evidenceStore;
	private final Clock clock;

	public ProviderEventRawEvidenceCleanupJob(
			ProviderEventEvidenceStore evidenceStore,
			Clock clock) {
		this.evidenceStore = evidenceStore;
		this.clock = clock;
	}

	@Scheduled(fixedDelayString = "${VNPAY_RAW_EVIDENCE_CLEANUP_DELAY_MS:3600000}")
	public void purgeExpiredRawEvidence() {
		evidenceStore.purgeExpiredRawEvidence(clock.instant());
	}
}
