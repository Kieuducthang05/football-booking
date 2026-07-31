package com.footballbooking.owner.application;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.owner.api.OwnerEvidenceResponse;
import com.footballbooking.owner.api.UploadOwnerEvidenceResponse;
import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.domain.EvidenceStatus;
import com.footballbooking.owner.domain.OwnerRequestEvidence;
import com.footballbooking.owner.infrastructure.OwnerRequestEvidenceRepository;
import com.footballbooking.storage.FileStorageService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class OwnerEvidenceService {

	private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

	private final OwnerRequestEvidenceRepository evidenceRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final FileStorageService fileStorageService;
	private final Clock clock;

	public OwnerEvidenceService(
			OwnerRequestEvidenceRepository evidenceRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			FileStorageService fileStorageService,
			Clock clock) {
		this.evidenceRepository = evidenceRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.fileStorageService = fileStorageService;
		this.clock = clock;
	}

	@Transactional
	public UploadOwnerEvidenceResponse upload(MultipartFile file, EvidenceCategory category, String title) {
		User user = requireApplicant();
		validateFile(file);
		try {
			FileStorageService.StoredFile stored = fileStorageService.store(file);
			OwnerRequestEvidence evidence = OwnerRequestEvidence.file(
					user, category, normalizeTitle(title), cleanFileName(file.getOriginalFilename()),
					actualContentType(file), file.getSize(), stored.storageKey());
			return UploadOwnerEvidenceResponse.from(evidenceRepository.saveAndFlush(evidence));
		}
		catch (IOException exception) {
			throw new BusinessException("FILE_STORAGE_ERROR", "Unable to store evidence file", HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Transactional
	public UploadOwnerEvidenceResponse addLink(EvidenceCategory category, String title, String externalUrl) {
		User user = requireApplicant();
		String url = normalizeHttpsUrl(externalUrl, false);
		OwnerRequestEvidence evidence = OwnerRequestEvidence.link(user, category, normalizeTitle(title), url);
		return UploadOwnerEvidenceResponse.from(evidenceRepository.saveAndFlush(evidence));
	}

	@Transactional
	public void delete(Long evidenceId) {
		Long userId = currentUserProvider.requireUserId();
		OwnerRequestEvidence evidence = evidenceRepository.findTemporaryByIdAndOwnerForUpdate(evidenceId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Temporary evidence not found"));
		try {
			if (evidence.getStorageKey() != null) fileStorageService.delete(evidence.getStorageKey());
			evidence.markDeleted();
			evidenceRepository.saveAndFlush(evidence);
		}
		catch (IOException exception) {
			throw new BusinessException("FILE_STORAGE_ERROR", "Unable to delete evidence file", HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Transactional(readOnly = true)
	public FileStorageService.StoredFileContent load(Long evidenceId) {
		Long userId = currentUserProvider.requireUserId();
		User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
		OwnerRequestEvidence evidence = evidenceRepository.findById(evidenceId)
				.filter(item -> item.getStatus() != EvidenceStatus.DELETED)
				.orElseThrow(() -> new ResourceNotFoundException("Evidence not found"));
		if (user.getRole() != UserRole.ADMIN && !evidence.getUploadedBy().getId().equals(userId)) {
			throw new BusinessException("EVIDENCE_ACCESS_DENIED", "You cannot access this evidence", HttpStatus.FORBIDDEN);
		}
		if (evidence.getStorageKey() == null) {
			throw new ResourceNotFoundException("Evidence has no file content");
		}
		try {
			return fileStorageService.load(evidence.getStorageKey());
		}
		catch (IOException exception) {
			throw new ResourceNotFoundException("Evidence content not found");
		}
	}

	@Transactional
	public int deleteExpiredTemporaryFiles() {
		Instant cutoff = clock.instant().minus(24, ChronoUnit.HOURS);
		int count = 0;
		for (OwnerRequestEvidence evidence : evidenceRepository
				.findAllByStatusAndCreatedAtBefore(EvidenceStatus.TEMPORARY, cutoff)) {
			try {
				if (evidence.getStorageKey() != null) fileStorageService.delete(evidence.getStorageKey());
				evidence.markDeleted();
				evidenceRepository.save(evidence);
				count++;
			}
			catch (IOException ignored) {
				// Keep the row temporary so the next scheduled run can retry the storage deletion.
			}
		}
		return count;
	}

	public String normalizeHttpsUrl(String value, boolean mapsOnly) {
		try {
			URI uri = new URI(value.trim());
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
			boolean validHost = mapsOnly
					? host.equals("maps.app.goo.gl") || host.equals("maps.google.com") || host.equals("www.google.com")
					: !host.isBlank();
			if (!"https".equalsIgnoreCase(uri.getScheme()) || !validHost || uri.getUserInfo() != null) {
				throw invalidUrl();
			}
			return uri.toString();
		}
		catch (URISyntaxException | NullPointerException exception) {
			throw invalidUrl();
		}
	}

	private User requireApplicant() {
		return userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.filter(user -> user.getRole() == UserRole.CUSTOMER || user.getRole() == UserRole.OWNER)
				.orElseThrow(() -> new BusinessException("OWNER_REQUEST_NOT_ALLOWED",
						"Only customers and owners can manage verification evidences", HttpStatus.CONFLICT));
	}

	private void validateFile(MultipartFile file) {
		if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_SIZE) {
			throw new BusinessException("INVALID_EVIDENCE_FILE", "Evidence file must be between 1 byte and 5 MB", HttpStatus.BAD_REQUEST);
		}
		String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
		if (!(name.endsWith(".pdf") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png"))) {
			throw new BusinessException("INVALID_EVIDENCE_FILE", "Only PDF, JPG, JPEG and PNG files are allowed", HttpStatus.BAD_REQUEST);
		}
		try (InputStream input = file.getInputStream()) {
			byte[] header = input.readNBytes(8);
			boolean valid = (name.endsWith(".pdf") && startsWith(header, new byte[] {'%', 'P', 'D', 'F', '-'}))
					|| ((name.endsWith(".jpg") || name.endsWith(".jpeg")) && header.length >= 3
							&& (header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff)
					|| (name.endsWith(".png") && startsWith(header, new byte[] {(byte) 0x89, 'P', 'N', 'G'}));
			if (!valid) throw new BusinessException("INVALID_EVIDENCE_FILE", "File content does not match its extension", HttpStatus.BAD_REQUEST);
		}
		catch (IOException exception) {
			throw new BusinessException("INVALID_EVIDENCE_FILE", "Unable to inspect evidence file", HttpStatus.BAD_REQUEST);
		}
	}

	private boolean startsWith(byte[] value, byte[] prefix) {
		if (value.length < prefix.length) return false;
		for (int i = 0; i < prefix.length; i++) if (value[i] != prefix[i]) return false;
		return true;
	}

	private String actualContentType(MultipartFile file) {
		String name = file.getOriginalFilename().toLowerCase(Locale.ROOT);
		return name.endsWith(".pdf") ? "application/pdf" : name.endsWith(".png") ? "image/png" : "image/jpeg";
	}

	private String cleanFileName(String name) {
		return name == null ? "evidence" : name.replaceAll("[^a-zA-Z0-9._-]", "_");
	}

	private String normalizeTitle(String title) {
		if (title == null || title.isBlank()) return null;
		String value = title.trim().replaceAll("\\s+", " ");
		if (value.length() > 150) throw new BusinessException("VALIDATION_ERROR", "Evidence title is too long", HttpStatus.BAD_REQUEST);
		return value;
	}

	private BusinessException invalidUrl() {
		return new BusinessException("VALIDATION_ERROR", "Evidence URL must be an absolute HTTPS URL", HttpStatus.BAD_REQUEST);
	}
}
