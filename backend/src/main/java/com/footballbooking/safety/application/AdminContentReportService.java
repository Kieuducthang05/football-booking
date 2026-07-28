package com.footballbooking.safety.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.admin.application.AdminAuditService;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.safety.api.ContentReportResponse;
import com.footballbooking.safety.api.ResolveContentReportRequest;
import com.footballbooking.safety.domain.ContentReport;
import com.footballbooking.safety.domain.ContentReportStatus;
import com.footballbooking.safety.infrastructure.ContentReportRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import java.time.Clock;

@Service
public class AdminContentReportService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final ContentReportRepository contentReportRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final AdminAuditService adminAuditService;
	private final Clock clock;

	public AdminContentReportService(
			ContentReportRepository contentReportRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			AdminAuditService adminAuditService,
			Clock clock) {
		this.contentReportRepository = contentReportRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.adminAuditService = adminAuditService;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<ContentReportResponse> list(
			ContentReportStatus status,
			int page,
			int size) {
		requireAdmin();
		validatePage(page, size);
		PageRequest pageRequest = PageRequest.of(
				page,
				size,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
		Page<ContentReport> result = status == null
				? contentReportRepository.findAll(pageRequest)
				: contentReportRepository.findAllByStatus(status, pageRequest);
		return PageResponse.of(
				result.getContent().stream().map(ContentReportResponse::from).toList(),
				page,
				size,
				result.getTotalElements());
	}

	@Transactional(readOnly = true)
	public ContentReportResponse detail(Long reportId) {
		requireAdmin();
		return contentReportRepository.findById(reportId)
				.map(ContentReportResponse::from)
				.orElseThrow(() -> new ResourceNotFoundException("Content report not found"));
	}

	@Transactional
	public ContentReportResponse resolve(
			Long reportId,
			ResolveContentReportRequest request) {
		User admin = requireAdmin();
		if (!request.status().isFinal()) {
			throw new BusinessException(
					"INVALID_REPORT_RESOLUTION_STATUS",
					"Report resolution status must be RESOLVED or REJECTED",
					HttpStatus.BAD_REQUEST);
		}
		ContentReport report = contentReportRepository.findByIdForUpdate(reportId)
				.orElseThrow(() -> new ResourceNotFoundException("Content report not found"));
		if (report.getStatus().isFinal()) {
			throw new BusinessException(
					"CONTENT_REPORT_ALREADY_RESOLVED",
					"Content report has already been resolved",
					HttpStatus.CONFLICT);
		}

		ContentReportStatus oldStatus = report.getStatus();
		String resolution = request.resolution().trim().replaceAll("\\s+", " ");
		report.resolve(request.status(), admin.getId(), resolution, clock.instant());
		contentReportRepository.saveAndFlush(report);
		adminAuditService.record(
				admin.getId(),
				request.status() == ContentReportStatus.RESOLVED
						? "CONTENT_REPORT_RESOLVED"
						: "CONTENT_REPORT_REJECTED",
				"CONTENT_REPORT",
				report.getId(),
				oldStatus.name(),
				request.status().name(),
				resolution);
		return ContentReportResponse.from(report);
	}

	private User requireAdmin() {
		return userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.filter(user -> user.getRole() == UserRole.ADMIN)
				.orElseThrow(() -> new BusinessException(
						"ACCESS_DENIED",
						"Administrator access is required",
						HttpStatus.FORBIDDEN));
	}

	private void validatePage(int page, int size) {
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
			throw validationError("size must be between 1 and 100");
		}
		if (page > Integer.MAX_VALUE / size) {
			throw validationError("page is too large");
		}
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}
}
