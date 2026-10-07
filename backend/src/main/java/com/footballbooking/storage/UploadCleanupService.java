package com.footballbooking.storage;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Removes physical uploads if the surrounding database transaction rolls back. */
@Component
public class UploadCleanupService {

	private static final Logger log = LoggerFactory.getLogger(UploadCleanupService.class);
	private final FileStorageService storage;

	public UploadCleanupService(FileStorageService storage) {
		this.storage = storage;
	}

	public void onRollback(FileStorageService.StoredFile file) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status == STATUS_ROLLED_BACK) {
						discard(file);
					}
				}
			});
		}
	}

	public void discard(FileStorageService.StoredFile file) {
		if (file == null) return;
		try {
			storage.delete(file.storageKey());
		}
		catch (IOException | RuntimeException exception) {
			// A rolled-back upload has no DB row: retain its key for operator recovery.
			log.error("Rollback upload cleanup failed storageKey={}", file.storageKey(), exception);
		}
	}
}
