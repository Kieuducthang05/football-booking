package com.footballbooking.auth.application;

import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;

@Component
@org.springframework.context.annotation.Profile("!demo")
public class SmtpPasswordResetMailSender implements PasswordResetMailSender {

	private final JavaMailSender mailSender;
	private final MailProperties properties;

	public SmtpPasswordResetMailSender(JavaMailSender mailSender, MailProperties properties) {
		this.mailSender = mailSender;
		this.properties = properties;
	}

	@Override
	public void sendCode(String recipient, String fullName, String code, Duration timeToLive) {
		if (properties.from() == null || properties.from().isBlank()) {
			throw unavailable();
		}

		long minutes = Math.max(1, timeToLive.toMinutes());
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(properties.from().trim());
		message.setTo(recipient);
		message.setSubject("Mã đặt lại mật khẩu Football Booking");
		message.setText("""
				Xin chào %s,

				Mã xác nhận đặt lại mật khẩu của bạn là: %s

				Mã có hiệu lực trong %d phút. Không chia sẻ mã này với bất kỳ ai.
				Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.

				Football Booking
				""".formatted(fullName, code, minutes));
		try {
			mailSender.send(message);
		}
		catch (MailException exception) {
			throw unavailable();
		}
	}

	private BusinessException unavailable() {
		return new BusinessException(
				"EMAIL_DELIVERY_UNAVAILABLE",
				"Password reset email cannot be sent right now",
				HttpStatus.SERVICE_UNAVAILABLE);
	}
}
