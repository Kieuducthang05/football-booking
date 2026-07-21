package com.footballbooking.notification.application;

public record NotificationCreatedEvent(
		Long notificationId,
		String recipientEmail,
		String title,
		String message) {
}
