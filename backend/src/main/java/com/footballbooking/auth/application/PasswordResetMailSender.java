package com.footballbooking.auth.application;

import java.time.Duration;

public interface PasswordResetMailSender {

	void sendCode(String recipient, String fullName, String code, Duration timeToLive);
}
