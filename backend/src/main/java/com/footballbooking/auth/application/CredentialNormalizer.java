package com.footballbooking.auth.application;

import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.AuthProperties;

@Component
public class CredentialNormalizer {

	private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+[1-9][0-9]{7,14}$");
	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
	private final String defaultCountryCode;

	public CredentialNormalizer(AuthProperties properties) {
		this.defaultCountryCode = properties.defaultCountryCode();
	}

	public String email(String email) {
		String normalized = email.trim().toLowerCase(Locale.ROOT);
		if (!EMAIL_PATTERN.matcher(normalized).matches()) {
			throw new BusinessException(
					"VALIDATION_ERROR",
					"Email format is invalid",
					HttpStatus.BAD_REQUEST);
		}
		return normalized;
	}

	public String fullName(String fullName) {
		return fullName.trim().replaceAll("\\s+", " ");
	}

	public String phone(String phone) {
		if (phone == null || phone.isBlank()) {
			return null;
		}

		String normalized = phone.replaceAll("[\\s().-]", "");
		if (normalized.startsWith("0")) {
			normalized = defaultCountryCode + normalized.substring(1);
		}
		else if (!normalized.startsWith("+") && normalized.startsWith(defaultCountryCode.substring(1))) {
			normalized = "+" + normalized;
		}

		if (!PHONE_PATTERN.matcher(normalized).matches()) {
			throw new BusinessException(
					"VALIDATION_ERROR",
					"Phone must be in E.164 format",
					HttpStatus.BAD_REQUEST);
		}
		return normalized;
	}
}
