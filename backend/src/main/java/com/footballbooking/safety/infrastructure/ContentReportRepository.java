package com.footballbooking.safety.infrastructure;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.safety.domain.ContentReport;
import com.footballbooking.safety.domain.ContentReportStatus;
import com.footballbooking.safety.domain.ContentReportTargetType;

import jakarta.persistence.LockModeType;

public interface ContentReportRepository extends JpaRepository<ContentReport, Long> {

	boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
			Long reporterId,
			ContentReportTargetType targetType,
			Long targetId,
			ContentReportStatus status);

	Page<ContentReport> findAllByStatus(ContentReportStatus status, Pageable pageable);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select report from ContentReport report where report.id = :id")
	Optional<ContentReport> findByIdForUpdate(@Param("id") Long id);
}
