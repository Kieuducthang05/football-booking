package com.footballbooking.storage;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {

	StoredFile store(MultipartFile file) throws IOException;

	StoredFileContent load(String storageKey) throws IOException;

	void delete(String storageKey) throws IOException;

	record StoredFile(String storageKey, String contentType, long size) {}

	record StoredFileContent(String fileName, String contentType, long size, InputStream inputStream) {}
}
