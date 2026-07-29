package com.footballbooking.user.api;

import jakarta.validation.constraints.Size;

public final class UpdateProfileRequest {

	@Size(max = 100)
	private String fullName;

	@Size(max = 30)
	private String phone;

	@Size(max = 2048)
	private String avatarUrl;

	private Long avatarFileId;

	private boolean fullNameProvided;
	private boolean phoneProvided;
	private boolean avatarUrlProvided;
	private boolean avatarFileIdProvided;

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

	public void setAvatarFileId(Long avatarFileId) {
		this.avatarFileId = avatarFileId;
		this.avatarFileIdProvided = true;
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

	public Long avatarFileId() {
		return avatarFileId;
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

	public boolean hasAvatarFileId() {
		return avatarFileIdProvided;
	}
}
