package com.footballbooking.file.application;

import java.io.IOException;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.domain.StoredFile;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.storage.FileStorageService;

@Service
public class FileAccessService {

	private final StoredFileRepository storedFileRepository;
	private final FileStorageService fileStorageService;
	private final CurrentUserProvider currentUserProvider;
	private final List<StoredFileAccessPolicy> accessPolicies;

	public FileAccessService(
			StoredFileRepository storedFileRepository,
			FileStorageService fileStorageService,
			CurrentUserProvider currentUserProvider,
			List<StoredFileAccessPolicy> accessPolicies) {
		this.storedFileRepository = storedFileRepository;
		this.fileStorageService = fileStorageService;
		this.currentUserProvider = currentUserProvider;
		this.accessPolicies = List.copyOf(accessPolicies);
	}

	@Transactional(readOnly = true)
	public StoredFileDescriptor requireAccessibleMetadata(Long fileId) {
		return requireAccessibleMetadata(fileId, currentUserProvider.requireUserId());
	}

	@Transactional(readOnly = true)
	public StoredFileDescriptor requireAccessibleMetadata(Long fileId, Long userId) {
		StoredFile file = storedFileRepository.findById(fileId)
				.orElseThrow(this::fileNotFound);
		StoredFileDescriptor descriptor = StoredFileDescriptor.from(file);
		if (!canAccess(userId, descriptor)) {
			throw fileNotFound();
		}
		return descriptor;
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadAuthorized(Long fileId) {
		return loadAuthorized(fileId, currentUserProvider.requireUserId());
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadAuthorized(Long fileId, Long userId) {
		StoredFile file = storedFileRepository.findById(fileId)
				.orElseThrow(this::fileNotFound);
		StoredFileDescriptor descriptor = StoredFileDescriptor.from(file);
		if (!canAccess(userId, descriptor)) {
			throw fileNotFound();
		}
		try {
			return new AuthorizedStoredFileContent(
					descriptor,
					fileStorageService.load(file.getStorageKey()));
		}
		catch (IOException exception) {
			throw fileNotFound();
		}
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadPublicAvatar(Long fileId) {
		return loadPublicImage(fileId, StoredFilePurpose.AVATAR);
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadPublicStadiumCover(Long fileId) {
		return loadPublicImage(fileId, StoredFilePurpose.STADIUM_COVER_IMAGE);
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadPublicStadiumDiagram(Long fileId) {
		return loadPublicImage(fileId, StoredFilePurpose.STADIUM_DIAGRAM);
	}

	private AuthorizedStoredFileContent loadPublicImage(
			Long fileId,
			StoredFilePurpose expectedPurpose) {
		StoredFile file = storedFileRepository.findById(fileId)
				.filter(candidate -> candidate.getPurpose() == expectedPurpose)
				.filter(candidate -> candidate.getStatus() == StoredFileStatus.ATTACHED)
				.orElseThrow(this::fileNotFound);
		try {
			return new AuthorizedStoredFileContent(
					StoredFileDescriptor.from(file),
					fileStorageService.load(file.getStorageKey()));
		}
		catch (IOException exception) {
			throw fileNotFound();
		}
	}

	private boolean canAccess(Long userId, StoredFileDescriptor file) {
		if (file.status() == StoredFileStatus.DELETED) {
			return false;
		}
		if (file.status() == StoredFileStatus.TEMPORARY) {
			return file.uploadedBy().equals(userId);
		}
		return accessPolicies.stream()
				.filter(policy -> policy.supports(file.purpose()))
				.anyMatch(policy -> policy.canAccess(userId, file));
	}

	private ResourceNotFoundException fileNotFound() {
		return new ResourceNotFoundException("File not found");
	}
}
