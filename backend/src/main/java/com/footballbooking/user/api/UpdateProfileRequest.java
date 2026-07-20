package com.footballbooking.user.api;

import jakarta.validation.constraints.Size;

public final class UpdateProfileRequest {

	@Size(max = 100)
	private String fullName;

	@Size(max = 30)
	private String phone;

	@Size(max = 2048)
	private String avatarUrl;

	private boolean fullNameProvided;
	private boolean phoneProvided;
	private boolean avatarUrlProvided;

	public void setFullName(String fullName) {
		this.fullName = fullName;
		this.fullNameProvided = true;
	}

	public void setPhone(String phone) {
		this.phone = phone;
		this.phoneProvided = true;
	}

	public void setAvatarUrl(String avatarUrl) {
		this.avatarUrl = avatarUrl;
		this.avatarUrlProvided = true;
	}

	public String fullName() {
		return fullName;
	}

	public String phone() {
		return phone;
	}

	public String avatarUrl() {
		return avatarUrl;
	}

	public boolean hasFullName() {
		return fullNameProvided;
	}

	public boolean hasPhone() {
		return phoneProvided;
	}

	public boolean hasAvatarUrl() {
		return avatarUrlProvided;
	}
}
