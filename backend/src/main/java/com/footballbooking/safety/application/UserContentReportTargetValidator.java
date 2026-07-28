package com.footballbooking.safety.application;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.safety.domain.ContentReportTargetType;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
class UserContentReportTargetValidator implements ContentReportTargetValidator {

	private final UserRepository userRepository;

	UserContentReportTargetValidator(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public ContentReportTargetType targetType() {
		return ContentReportTargetType.USER;
	}

	@Override
	public void validateTarget(Long targetId, Long reporterId) {
		if (targetId.equals(reporterId)) {
			throw new BusinessException(
					"SELF_REPORT_NOT_ALLOWED",
					"You cannot report your own account",
					HttpStatus.BAD_REQUEST);
		}
		userRepository.findById(targetId)
				.filter(User::isActive)
				.orElseThrow(() -> new ResourceNotFoundException("Report target not found"));
	}
}
