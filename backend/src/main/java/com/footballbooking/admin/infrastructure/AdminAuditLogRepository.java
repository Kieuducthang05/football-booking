package com.footballbooking.admin.infrastructure;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.admin.domain.AdminAuditLog;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {

	List<AdminAuditLog> findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc(
			String targetType,
			Long targetId);
}
