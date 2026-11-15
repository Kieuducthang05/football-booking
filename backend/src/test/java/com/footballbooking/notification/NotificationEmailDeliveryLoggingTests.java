package com.footballbooking.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.footballbooking.notification.application.NotificationCreatedEvent;
import com.footballbooking.notification.application.NotificationEmailDeliveryListener;
import com.footballbooking.notification.application.NotificationEmailSender;

class NotificationEmailDeliveryLoggingTests {
	@Test void failureIsTraceableWithoutLoggingMailDataOrThrowable() {
		var sender = mock(NotificationEmailSender.class);
		var event = new NotificationCreatedEvent(42L, "private@example.test", "private subject", "private body");
		doThrow(new IllegalStateException("smtp detail " + event.recipientEmail(),
				new RuntimeException("nested smtp detail"))).when(sender)
				.send(event.recipientEmail(), event.title(), event.message());
		Logger logger = (Logger) LoggerFactory.getLogger(NotificationEmailDeliveryListener.class);
		var captured = new ListAppender<ILoggingEvent>();
		captured.start();
		logger.addAppender(captured);
		try {
			new NotificationEmailDeliveryListener(sender).deliver(event);
			assertThat(captured.list).singleElement().satisfies(entry -> {
				assertThat(entry.getLevel()).isEqualTo(Level.WARN);
				assertThat(entry.getFormattedMessage()).contains("42", "IllegalStateException")
						.doesNotContain(event.recipientEmail(), event.title(), event.message(), "smtp detail");
				assertThat(entry.getThrowableProxy()).isNull();
				assertThat(entry.getArgumentArray()).containsExactly(42L, "IllegalStateException");
			});
		} finally {
			logger.detachAppender(captured);
			captured.stop();
		}
	}
}
