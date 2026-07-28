package com.footballbooking.chat.application;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.admin.application.AdminAuditService;
import com.footballbooking.chat.api.AdminChatContextMessageResponse;
import com.footballbooking.chat.api.AdminChatReportContextResponse;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.safety.domain.ContentReport;
import com.footballbooking.safety.domain.ContentReportTargetType;
import com.footballbooking.safety.infrastructure.ContentReportRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class AdminChatReportContextService {

	private static final String DELETED_PLACEHOLDER = "Tin nhắn đã được thu hồi";

	private final ContentReportRepository reportRepository;
	private final ChatMessageRepository messageRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final AdminAuditService adminAuditService;

	public AdminChatReportContextService(
			ContentReportRepository reportRepository,
			ChatMessageRepository messageRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			AdminAuditService adminAuditService) {
		this.reportRepository = reportRepository;
		this.messageRepository = messageRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.adminAuditService = adminAuditService;
	}

	@Transactional
	public AdminChatReportContextResponse context(
			Long reportId,
			String auditReason) {
		User admin = requireAdmin();
		String reason = normalizeReason(auditReason);
		ContentReport report = reportRepository.findById(reportId)
				.filter(candidate -> candidate.getTargetType()
						== ContentReportTargetType.MESSAGE)
				.orElseThrow(() -> new ResourceNotFoundException(
						"Message content report not found"));
		ChatMessage reported = messageRepository.findById(report.getTargetId())
				.orElseThrow(() -> new ResourceNotFoundException("Reported message not found"));
		List<ChatMessage> before = new ArrayList<>(
				messageRepository.findTop5ByConversationIdAndIdLessThanOrderByIdDesc(
				reported.getConversationId(),
				reported.getId()));
		Collections.reverse(before);
		List<ChatMessage> context = new ArrayList<>(11);
		context.addAll(before);
		context.add(reported);
		context.addAll(
				messageRepository.findTop5ByConversationIdAndIdGreaterThanOrderByIdAsc(
						reported.getConversationId(),
						reported.getId()));
		Map<Long, User> usersById = new HashMap<>();
		for (User user : userRepository.findAllById(
				context.stream().map(ChatMessage::getSenderId).distinct().toList())) {
			usersById.put(user.getId(), user);
		}
		List<AdminChatContextMessageResponse> messages = context.stream()
				.map(message -> {
					User sender = usersById.get(message.getSenderId());
					return new AdminChatContextMessageResponse(
							message.getId(),
							message.getSenderId(),
							sender == null ? "Tài khoản không còn tồn tại" : sender.getFullName(),
							message.getType(),
							message.getStatus() == MessageStatus.ACTIVE
									? message.getContent()
									: DELETED_PLACEHOLDER,
							message.getStatus(),
							message.getEditedAt(),
							message.getCreatedAt(),
							message.getId().equals(reported.getId()));
				})
				.toList();
		adminAuditService.record(
				admin.getId(),
				"CHAT_REPORT_CONTEXT_VIEWED",
				"CONTENT_REPORT",
				reportId,
				null,
				"MESSAGE_CONTEXT_VIEWED",
				reason);
		return new AdminChatReportContextResponse(
				reportId,
				reported.getConversationId(),
				reported.getId(),
				messages);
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

	private String normalizeReason(String value) {
		String reason = value == null ? "" : value.strip().replaceAll("\\s+", " ");
		if (reason.length() < 10 || reason.length() > 500) {
			throw new BusinessException(
					"VALIDATION_ERROR",
					"auditReason must contain between 10 and 500 characters",
					HttpStatus.BAD_REQUEST);
		}
		return reason;
	}
}
