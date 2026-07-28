package com.footballbooking.safety.application;

import java.time.Clock;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.safety.api.ContentReportResponse;
import com.footballbooking.safety.api.CreateContentReportRequest;
import com.footballbooking.safety.domain.ContentReport;
import com.footballbooking.safety.domain.ContentReportStatus;
import com.footballbooking.safety.infrastructure.ContentReportRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class ContentReportService {

	private final ContentReportRepository contentReportRepository;
	private final ContentReportTargetValidatorRegistry validatorRegistry;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final Clock clock;

	public ContentReportService(
			ContentReportRepository contentReportRepository,
			ContentReportTargetValidatorRegistry validatorRegistry,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			Clock clock) {
		this.contentReportRepository = contentReportRepository;
		this.validatorRegistry = validatorRegistry;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.clock = clock;
	}

	@Transactional
	public ContentReportResponse create(CreateContentReportRequest request) {
		Long reporterId = currentUserProvider.requireUserId();
		userRepository.findByIdForUpdate(reporterId)
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"REPORT_NOT_ALLOWED",
						"Only active users can report content",
						HttpStatus.FORBIDDEN));
		validatorRegistry.validate(request.targetType(), request.targetId(), reporterId);
		if (contentReportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
				reporterId,
				request.targetType(),
				request.targetId(),
				ContentReportStatus.PENDING)) {
			throw duplicatePendingReport();
		}

		ContentReport report = ContentReport.create(
				reporterId,
				request.targetType(),
				request.targetId(),
				request.reason(),
				normalizeOptional(request.description()),
				clock.instant());
		try {
			return ContentReportResponse.from(contentReportRepository.saveAndFlush(report));
		}
		catch (DataIntegrityViolationException exception) {
			throw duplicatePendingReport();
		}
	}

	private String normalizeOptional(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim().replaceAll("\\s+", " ");
	}

	private BusinessException duplicatePendingReport() {
		return new BusinessException(
				"CONTENT_REPORT_ALREADY_PENDING",
				"You already have a pending report for this content",
				HttpStatus.CONFLICT);
	}
}
