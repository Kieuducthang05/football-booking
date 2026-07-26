package com.footballbooking.owner.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OwnerEvidenceCleanupJob {

	private final OwnerEvidenceService ownerEvidenceService;

	public OwnerEvidenceCleanupJob(OwnerEvidenceService ownerEvidenceService) {
		this.ownerEvidenceService = ownerEvidenceService;
	}

	@Scheduled(fixedDelayString = "${OWNER_EVIDENCE_CLEANUP_DELAY_MS:3600000}")
	public void deleteExpiredTemporaryFiles() {
		ownerEvidenceService.deleteExpiredTemporaryFiles();
	}
}
