package com.footballbooking.auth.application;

import org.springframework.http.HttpStatus;

import com.footballbooking.common.exception.BusinessException;

public class InvalidPasswordResetCodeException extends BusinessException {

	public InvalidPasswordResetCodeException() {
		super(
				"PASSWORD_RESET_CODE_INVALID",
				"The password reset code is invalid or expired",
				HttpStatus.BAD_REQUEST);
	}
}
