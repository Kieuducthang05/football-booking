package com.footballbooking.file.application;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties("app.files")
public record StoredFileProperties(
		DataSize maximumSize,
		Duration temporaryTtl,
		List<String> chatAllowedExtensions) {

	private static final Set<String> SUPPORTED_CHAT_EXTENSIONS =
			Set.of("jpg", "jpeg", "png", "webp", "pdf", "txt");

	public StoredFileProperties {
		if (maximumSize == null || maximumSize.toBytes() < 1
				|| maximumSize.toBytes() > 5L * 1024 * 1024) {
			throw new IllegalStateException("Stored file maximum size must be between 1 byte and 5 MB");
		}
		if (temporaryTtl == null || temporaryTtl.isZero() || temporaryTtl.isNegative()) {
			throw new IllegalStateException("Stored file temporary TTL must be positive");
		}
		if (chatAllowedExtensions == null || chatAllowedExtensions.isEmpty()) {
			throw new IllegalStateException(
					"At least one chat attachment extension must be allowed");
		}
		chatAllowedExtensions = chatAllowedExtensions.stream()
				.map(extension -> extension == null
						? ""
						: extension.strip().replaceFirst("^\\.", "").toLowerCase(Locale.ROOT))
				.distinct()
				.toList();
		if (chatAllowedExtensions.stream().anyMatch(String::isBlank)
				|| !SUPPORTED_CHAT_EXTENSIONS.containsAll(chatAllowedExtensions)) {
			throw new IllegalStateException(
					"Chat attachment extensions contain an unsupported value");
		}
	}
}
