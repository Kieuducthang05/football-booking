package com.footballbooking.community.api;

public record PostPermissionsResponse(
		boolean canEdit,
		boolean canDelete,
		boolean canReport) {
}
