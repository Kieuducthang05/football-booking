package com.footballbooking.config.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;

@Component
public class CurrentUserProvider {

	public Long requireUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated()) {
			throw new BusinessException("INVALID_TOKEN", "Authentication is required", HttpStatus.UNAUTHORIZED);
		}
		try {
			return Long.valueOf(authentication.getName());
		}
		catch (NumberFormatException exception) {
			throw new BusinessException("INVALID_TOKEN", "Access token is invalid", HttpStatus.UNAUTHORIZED);
		}
	}
}
