package com.footballbooking.notification.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.footballbooking.notification.application.NotificationEmailSender;

@Component
public class LoggingNotificationEmailSender implements NotificationEmailSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingNotificationEmailSender.class);

	@Override
	public void send(String recipientEmail, String subject, String message) {
		log.info("Email notification queued for {} with subject '{}'", recipientEmail, subject);
	}
}
