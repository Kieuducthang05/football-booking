package com.footballbooking.notification.api;

import java.time.Instant;

import com.footballbooking.notification.domain.Notification;
import com.footballbooking.notification.domain.NotificationType;

public record NotificationResponse(
		Long id,
		NotificationType type,
		String title,
		String message,
		String referenceType,
		Long referenceId,
		Instant readAt,
		Instant createdAt) {

	public static NotificationResponse from(Notification notification) {
		return new NotificationResponse(
				notification.getId(),
				notification.getType(),
				notification.getTitle(),
				notification.getMessage(),
				notification.getReferenceType(),
				notification.getReferenceId(),
				notification.getReadAt(),
				notification.getCreatedAt());
	}
}
