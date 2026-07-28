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
}
