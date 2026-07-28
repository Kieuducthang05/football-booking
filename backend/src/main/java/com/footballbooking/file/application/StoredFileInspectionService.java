package com.footballbooking.file.application;

import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.file.domain.StoredFilePurpose;

@Component
class StoredFileInspectionService {

	private static final byte[] PNG_SIGNATURE = {
			(byte) 0x89, 'P', 'N', 'G', '\r', '\n', (byte) 0x1a, '\n'
	};

	private final StoredFileProperties properties;

	StoredFileInspectionService(StoredFileProperties properties) {
		this.properties = properties;
	}

	InspectedFile inspect(StoredFilePurpose purpose, MultipartFile file) {
		long maximumSize = properties.maximumSize().toBytes();
		if (file == null || file.isEmpty() || file.getSize() < 1 || file.getSize() > maximumSize) {
			throw invalidFile("File must be between 1 byte and 5 MB");
		}

		String originalFileName = cleanFileName(file.getOriginalFilename());
		String extension = extensionOf(originalFileName);
		MessageDigest digest = sha256();
		byte[] header = new byte[12];
		int headerLength = 0;
		long actualSize = 0;
		boolean containsNullByte = false;
		try (InputStream rawInput = file.getInputStream();
				DigestInputStream input = new DigestInputStream(rawInput, digest)) {
			byte[] buffer = new byte[8192];
			int read;
			while ((read = input.read(buffer)) != -1) {
				if (headerLength < header.length) {
					int copied = Math.min(read, header.length - headerLength);
					System.arraycopy(buffer, 0, header, headerLength, copied);
					headerLength += copied;
				}
				actualSize += read;
				for (int index = 0; index < read; index++) {
					if (buffer[index] == 0) {
						containsNullByte = true;
						break;
					}
				}
				if (actualSize > maximumSize) {
					throw invalidFile("File must be between 1 byte and 5 MB");
				}
			}
		}
		catch (IOException exception) {
			throw invalidFile("Unable to inspect uploaded file");
		}
		if (actualSize < 1) {
			throw invalidFile("File must be between 1 byte and 5 MB");
		}

		String contentType = detectContentType(
				purpose,
				extension,
				header,
				headerLength,
				containsNullByte);
		return new InspectedFile(
				originalFileName,
				contentType,
				actualSize,
				HexFormat.of().formatHex(digest.digest()));
	}

	private String detectContentType(
			StoredFilePurpose purpose,
			String extension,
			byte[] header,
			int length,
			boolean containsNullByte) {
		String normalizedExtension = extension.replaceFirst("^\\.", "");
		if (purpose == StoredFilePurpose.CHAT_ATTACHMENT
				&& !properties.chatAllowedExtensions().contains(normalizedExtension)) {
			throw invalidFile("This chat attachment file type is not allowed");
		}
		if ((".jpg".equals(extension) || ".jpeg".equals(extension))
				&& length >= 3
				&& (header[0] & 0xff) == 0xff
				&& (header[1] & 0xff) == 0xd8
				&& (header[2] & 0xff) == 0xff) {
			return "image/jpeg";
		}
		if (".png".equals(extension) && startsWith(header, length, PNG_SIGNATURE)) {
			return "image/png";
		}
		if (".webp".equals(extension)
				&& length >= 12
				&& asciiEquals(header, 0, "RIFF")
				&& asciiEquals(header, 8, "WEBP")) {
			return "image/webp";
		}
		if (purpose == StoredFilePurpose.CHAT_ATTACHMENT
				&& ".pdf".equals(extension)
				&& length >= 5
				&& asciiEquals(header, 0, "%PDF-")) {
			return "application/pdf";
		}
		if (purpose == StoredFilePurpose.CHAT_ATTACHMENT
				&& ".txt".equals(extension)
				&& !containsNullByte) {
			return "text/plain";
		}
		if (purpose == StoredFilePurpose.CHAT_ATTACHMENT) {
			throw invalidFile(
					"Chat attachments must match an allowed image, PDF or text format");
		}
		throw invalidFile("Only JPEG, PNG and WEBP files with matching content are allowed");
	}

	private boolean startsWith(byte[] value, int length, byte[] prefix) {
		if (length < prefix.length) {
			return false;
		}
		for (int index = 0; index < prefix.length; index++) {
			if (value[index] != prefix[index]) {
				return false;
			}
		}
		return true;
	}

	private boolean asciiEquals(byte[] value, int offset, String expected) {
		for (int index = 0; index < expected.length(); index++) {
			if (value[offset + index] != (byte) expected.charAt(index)) {
				return false;
			}
		}
		return true;
	}

	private String cleanFileName(String name) {
		if (name == null || name.isBlank()) {
			throw invalidFile("Original file name is required");
		}
		String value = name.replace('\\', '/');
		value = value.substring(value.lastIndexOf('/') + 1)
				.replaceAll("[\\p{Cntrl}]", "")
				.trim();
		if (value.isBlank()) {
			throw invalidFile("Original file name is required");
		}
		return value.length() <= 255 ? value : value.substring(value.length() - 255);
	}

	private String extensionOf(String name) {
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
	}

	private MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is not available", exception);
		}
	}

	private BusinessException invalidFile(String message) {
		return new BusinessException("INVALID_STORED_FILE", message, HttpStatus.BAD_REQUEST);
	}
}
