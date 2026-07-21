package com.footballbooking.admin.application;

import java.time.Clock;

import org.springframework.stereotype.Service;

import com.footballbooking.admin.domain.AdminAuditLog;
import com.footballbooking.admin.infrastructure.AdminAuditLogRepository;

@Service
public class AdminAuditService {

	private final AdminAuditLogRepository auditLogRepository;
	private final Clock clock;

	public AdminAuditService(AdminAuditLogRepository auditLogRepository, Clock clock) {
		this.auditLogRepository = auditLogRepository;
		this.clock = clock;
	}

	public void record(
			Long adminId,
			String action,
			String targetType,
			Long targetId,
			String oldValue,
			String newValue,
			String reason) {
		auditLogRepository.save(AdminAuditLog.record(
				adminId,
				action,
				targetType,
				targetId,
				oldValue,
				newValue,
				reason,
				clock.instant()));
	}
}
