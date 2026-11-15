package com.footballbooking.notification.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificationEmailDeliveryListener {

	private static final Logger log = LoggerFactory.getLogger(NotificationEmailDeliveryListener.class);

	private final NotificationEmailSender emailSender;

	public NotificationEmailDeliveryListener(NotificationEmailSender emailSender) {
		this.emailSender = emailSender;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void deliver(NotificationCreatedEvent event) {
		try {
			emailSender.send(event.recipientEmail(), event.title(), event.message());
		}
		catch (RuntimeException exception) {
			log.warn(
					"Email delivery failed for notification {} after the business transaction committed (type={})",
					event.notificationId(),
					exception.getClass().getSimpleName());
		}
	}
}
