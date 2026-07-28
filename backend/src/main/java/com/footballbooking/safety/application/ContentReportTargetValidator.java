package com.footballbooking.safety.application;

import com.footballbooking.safety.domain.ContentReportTargetType;

/**
 * A feature module contributes one bean per report target type. This keeps the
 * safety foundation independent from community and chat persistence.
 */
public interface ContentReportTargetValidator {

	ContentReportTargetType targetType();

	void validateTarget(Long targetId, Long reporterId);
}
