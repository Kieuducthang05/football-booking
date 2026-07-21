package com.footballbooking.notification.application;

public interface NotificationEmailSender {

	void send(String recipientEmail, String subject, String message);
}
