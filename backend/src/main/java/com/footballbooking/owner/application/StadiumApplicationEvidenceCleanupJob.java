package com.footballbooking.owner.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StadiumApplicationEvidenceCleanupJob {

	private final StadiumApplicationEvidenceService evidenceService;

	public StadiumApplicationEvidenceCleanupJob(StadiumApplicationEvidenceService evidenceService) {
		this.evidenceService = evidenceService;
	}

	@Scheduled(fixedDelayString = "${STADIUM_APPLICATION_EVIDENCE_CLEANUP_DELAY_MS:3600000}")
	public void deleteExpiredTemporaryFiles() {
		evidenceService.deleteExpiredTemporaryFiles();
	}
}
