package com.footballbooking.auth.application;

import org.springframework.http.HttpStatus;

import com.footballbooking.common.exception.BusinessException;

public class InvalidRefreshTokenException extends BusinessException {

	public InvalidRefreshTokenException() {
		super("REFRESH_TOKEN_INVALID", "Refresh token is invalid or expired", HttpStatus.UNAUTHORIZED);
	}
}
