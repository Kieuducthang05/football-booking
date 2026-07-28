package com.footballbooking.file.application;

import com.footballbooking.storage.FileStorageService;

public record AuthorizedStoredFileContent(
		StoredFileDescriptor metadata,
		FileStorageService.StoredFileContent content) {
}
