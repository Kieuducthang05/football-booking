package com.footballbooking.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class LocalFileStorageService implements FileStorageService {

	private static final Pattern STORAGE_KEY = Pattern.compile(
			"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(?:\\.(?:pdf|txt|jpg|jpeg|png|webp))?");

	private final Path root;

	public LocalFileStorageService(FileStorageProperties properties) {
		this.root = Path.of(properties.localDirectory()).toAbsolutePath().normalize();
		try {
			Files.createDirectories(root);
		}
		catch (IOException exception) {
			throw new IllegalStateException("Unable to initialize file storage", exception);
		}
	}

	@Override
	public StoredFile store(MultipartFile file) throws IOException {
		String extension = extensionOf(file.getOriginalFilename());
		String key = UUID.randomUUID() + extension;
		Path target = resolve(key);
		boolean created = false;
		long size;
		try (InputStream inputStream = file.getInputStream()) {
			try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
				created = true;
				size = inputStream.transferTo(output);
			}
		}
		catch (IOException | RuntimeException exception) {
			try {
				if (created) Files.deleteIfExists(target);
			}
			catch (IOException cleanupException) {
				exception.addSuppressed(cleanupException);
			}
			throw exception;
		}
		return new StoredFile(key, file.getContentType(), size);
	}

	@Override
	public StoredFileContent load(String storageKey) throws IOException {
		Path path = resolve(storageKey);
		var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
		if (!attributes.isRegularFile()) {
			throw new IOException("Stored entry must be a regular file");
		}
		return new StoredFileContent(
				path.getFileName().toString(),
				contentType(path),
				attributes.size(),
				Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS));
	}

	@Override
	public void delete(String storageKey) throws IOException {
		Files.deleteIfExists(resolve(storageKey));
	}

	private Path resolve(String storageKey) {
		if (storageKey == null || !STORAGE_KEY.matcher(storageKey).matches()) {
			throw new IllegalArgumentException("Invalid storage key");
		}
		return root.resolve(storageKey);
	}

	private String extensionOf(String name) {
		if (name == null || !name.contains(".")) return "";
		String extension = name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT);
		return switch (extension) {
			case ".pdf", ".txt", ".jpg", ".jpeg", ".png", ".webp" -> extension;
			default -> "";
		};
	}

	private String contentType(Path path) throws IOException {
		String detected = Files.probeContentType(path);
		return detected == null ? "application/octet-stream" : detected;
	}
}
