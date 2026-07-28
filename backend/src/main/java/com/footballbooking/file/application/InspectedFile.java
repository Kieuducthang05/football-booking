package com.footballbooking.file.application;

record InspectedFile(
		String originalFileName,
		String contentType,
		long fileSize,
		String checksumSha256) {
}
