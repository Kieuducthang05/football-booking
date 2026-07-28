package com.footballbooking.safety.application;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.safety.domain.ContentReportTargetType;

@Component
public class ContentReportTargetValidatorRegistry {

	private final Map<ContentReportTargetType, ContentReportTargetValidator> validators;

	public ContentReportTargetValidatorRegistry(List<ContentReportTargetValidator> validators) {
		Map<ContentReportTargetType, ContentReportTargetValidator> registered =
				new EnumMap<>(ContentReportTargetType.class);
		for (ContentReportTargetValidator validator : validators) {
			ContentReportTargetValidator previous = registered.put(validator.targetType(), validator);
			if (previous != null) {
				throw new IllegalStateException(
						"Multiple content report validators registered for " + validator.targetType());
			}
		}
		this.validators = Map.copyOf(registered);
	}

	public void validate(
			ContentReportTargetType targetType,
			Long targetId,
			Long reporterId) {
		ContentReportTargetValidator validator = validators.get(targetType);
		if (validator == null) {
			throw new BusinessException(
					"REPORT_TARGET_NOT_SUPPORTED",
					"Reporting this content type is not available",
					HttpStatus.BAD_REQUEST);
		}
		validator.validateTarget(targetId, reporterId);
	}
}
