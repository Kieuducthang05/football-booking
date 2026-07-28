package com.footballbooking.community.api;

public record CommentPermissionsResponse(
		boolean canEdit,
		boolean canDelete,
		boolean canReport) {
}
