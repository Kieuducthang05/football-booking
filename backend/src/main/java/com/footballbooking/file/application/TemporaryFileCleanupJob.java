package com.footballbooking.file.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TemporaryFileCleanupJob {

	private final StoredFileService storedFileService;

	public TemporaryFileCleanupJob(StoredFileService storedFileService) {
		this.storedFileService = storedFileService;
	}

	@Scheduled(fixedDelayString = "${STORED_FILE_CLEANUP_DELAY_MS:3600000}")
	public void cleanupExpiredTemporaryFiles() {
		storedFileService.cleanupExpiredTemporaryFiles();
	}

	@Scheduled(fixedDelayString = "${STORED_FILE_DELETION_RETRY_DELAY_MS:60000}")
	public void retryPhysicalDeletions() {
		storedFileService.cleanupDeletedFiles();
	}
}
