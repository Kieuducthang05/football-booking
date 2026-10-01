package com.footballbooking.auth.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AuthDataCleanupJob {

	private final AuthDataCleanupService cleanupService;

	public AuthDataCleanupJob(AuthDataCleanupService cleanupService) {
		this.cleanupService = cleanupService;
	}

	@Scheduled(fixedDelayString = "${AUTH_DATA_CLEANUP_DELAY_MS:3600000}")
	public void cleanupExpiredAuthenticationData() {
		cleanupService.cleanupExpiredAuthenticationData();
	}
}
