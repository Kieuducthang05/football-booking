package com.footballbooking.file.application;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.domain.StoredFile;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.storage.FileStorageService;
import com.footballbooking.storage.UploadCleanupService;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@Service
public class StoredFileService {

	private static final Logger log = LoggerFactory.getLogger(StoredFileService.class);
	private static final int MAXIMUM_ATTACH_BATCH_SIZE = 100;
	private static final int CLEANUP_BATCH_SIZE = 100;

	private final StoredFileRepository storedFileRepository;
	private final FileStorageService fileStorageService;
	private final StoredFileInspectionService inspectionService;
	private final StoredFileProperties properties;
	private final CurrentUserProvider currentUserProvider;
	private final Clock clock;
	private final Counter cleanupFailureCounter;
	private final UploadCleanupService uploadCleanup;
	private final ActivityRateLimitService rateLimits;

	public StoredFileService(
			StoredFileRepository storedFileRepository,
			FileStorageService fileStorageService,
			StoredFileInspectionService inspectionService,
			StoredFileProperties properties,
			CurrentUserProvider currentUserProvider,
			Clock clock,
			MeterRegistry meterRegistry,
			UploadCleanupService uploadCleanup,
			ActivityRateLimitService rateLimits) {
		this.uploadCleanup = uploadCleanup;
		this.rateLimits = rateLimits;
		this.storedFileRepository = storedFileRepository;
		this.fileStorageService = fileStorageService;
		this.inspectionService = inspectionService;
		this.properties = properties;
		this.currentUserProvider = currentUserProvider;
		this.clock = clock;
		this.cleanupFailureCounter = meterRegistry.counter(
				"football.stored.file.cleanup.failure");
	}

	@Transactional
	public StoredFileDescriptor upload(StoredFilePurpose purpose, MultipartFile file) {
		if (purpose == null) {
			throw validationError("File purpose is required");
		}
		Long uploaderId = currentUserProvider.requireUserId();
		rateLimits.check(ActivityRateLimitAction.FILE_UPLOAD, uploaderId);
		if (purpose == StoredFilePurpose.POST_MEDIA) {
			rateLimits.check(ActivityRateLimitAction.POST_UPLOAD, uploaderId);
		}
		else if (purpose == StoredFilePurpose.CHAT_ATTACHMENT) {
			rateLimits.check(ActivityRateLimitAction.CHAT_UPLOAD, uploaderId);
		}
		InspectedFile inspected = inspectionService.inspect(purpose, file);
		FileStorageService.StoredFile physicalFile = null;
		try {
			physicalFile = fileStorageService.store(file);
			uploadCleanup.onRollback(physicalFile);
			if (physicalFile.size() != inspected.fileSize()) {
				throw new BusinessException(
						"FILE_STORAGE_ERROR",
						"Stored file size does not match the upload",
						HttpStatus.INTERNAL_SERVER_ERROR);
			}
			Instant now = clock.instant();
			StoredFile storedFile = StoredFile.temporary(
					uploaderId,
					purpose,
					inspected.originalFileName(),
					inspected.contentType(),
					inspected.fileSize(),
					physicalFile.storageKey(),
					inspected.checksumSha256(),
					now,
					now.plus(properties.temporaryTtl()));
			return StoredFileDescriptor.from(storedFileRepository.saveAndFlush(storedFile));
		}
		catch (IOException exception) {
			uploadCleanup.discard(physicalFile);
			throw new BusinessException(
					"FILE_STORAGE_ERROR",
					"Unable to store uploaded file",
					HttpStatus.INTERNAL_SERVER_ERROR);
		}
		catch (RuntimeException exception) {
			uploadCleanup.discard(physicalFile);
			throw exception;
		}
	}

	@Transactional
	public void deleteTemporary(Long fileId) {
		Long uploaderId = currentUserProvider.requireUserId();
		StoredFile file = storedFileRepository.findByIdForUpdate(fileId)
				.filter(candidate -> candidate.getUploadedBy().equals(uploaderId))
				.filter(candidate -> candidate.getStatus() == StoredFileStatus.TEMPORARY)
				.orElseThrow(() -> new ResourceNotFoundException("Temporary file not found"));
		deletePhysical(file);
		file.markDeleted(clock.instant());
		file.recordPhysicalDeletionAttempt(clock.instant(), true);
		storedFileRepository.saveAndFlush(file);
	}

	@Transactional
	public void retireAttachedFile(
			Long fileId,
			Long uploaderId,
			StoredFilePurpose expectedPurpose) {
		StoredFile file = storedFileRepository.findByIdForUpdate(fileId)
				.filter(candidate -> candidate.getUploadedBy().equals(uploaderId))
				.filter(candidate -> candidate.getPurpose() == expectedPurpose)
				.filter(candidate -> candidate.getStatus() == StoredFileStatus.ATTACHED)
				.orElseThrow(this::invalidSelection);
		String storageKey = file.getStorageKey();
		file.markDeleted(clock.instant());
		storedFileRepository.saveAndFlush(file);

		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				try {
					fileStorageService.delete(storageKey);
				}
				catch (IOException | RuntimeException exception) {
					cleanupFailureCounter.increment();
					log.warn("Retired stored file cleanup failed fileId={}", fileId, exception);
				}
			}
		});
	}

	@Transactional(readOnly = true)
	public List<StoredFileDescriptor> findDescriptors(Collection<Long> fileIds) {
		if (fileIds == null || fileIds.isEmpty()) {
			return List.of();
		}
		Set<Long> uniqueIds = new LinkedHashSet<>(fileIds);
		if (uniqueIds.stream().anyMatch(id -> id == null || id < 1)) {
			throw validationError("File IDs must be positive");
		}
		return storedFileRepository.findAllById(uniqueIds).stream()
				.filter(file -> file.getStatus() != StoredFileStatus.DELETED)
				.map(StoredFileDescriptor::from)
				.toList();
	}

	/**
	 * Atomically validates and marks a feature's file IDs as attached. Callers
	 * should invoke this inside the same transaction that creates their post or
	 * message attachment rows.
	 */
	@Transactional
	public List<StoredFileDescriptor> attachOwnedTemporaryFiles(
			Long uploaderId,
			StoredFilePurpose expectedPurpose,
			Collection<Long> fileIds) {
		if (uploaderId == null || expectedPurpose == null || fileIds == null) {
			throw validationError("Uploader, purpose and file IDs are required");
		}
		if (fileIds.isEmpty()) {
			return List.of();
		}
		if (fileIds.size() > MAXIMUM_ATTACH_BATCH_SIZE) {
			throw validationError("Too many files were selected");
		}

		Set<Long> uniqueIds = new LinkedHashSet<>(fileIds);
		if (uniqueIds.size() != fileIds.size() || uniqueIds.stream().anyMatch(id -> id == null || id < 1)) {
			throw validationError("File IDs must be positive and unique");
		}

		List<StoredFile> files = storedFileRepository.findAllByIdForUpdate(uniqueIds);
		if (files.size() != uniqueIds.size()) {
			throw invalidSelection();
		}
		Instant now = clock.instant();
		Map<Long, StoredFile> filesById = new HashMap<>();
		for (StoredFile file : files) {
			if (!file.getUploadedBy().equals(uploaderId)
					|| file.getPurpose() != expectedPurpose
					|| file.getStatus() != StoredFileStatus.TEMPORARY
					|| file.getExpiresAt() == null
					|| !file.getExpiresAt().isAfter(now)) {
				throw invalidSelection();
			}
			file.attach(now);
			filesById.put(file.getId(), file);
		}
		storedFileRepository.saveAllAndFlush(files);

		List<StoredFileDescriptor> result = new ArrayList<>(fileIds.size());
		for (Long fileId : fileIds) {
			result.add(StoredFileDescriptor.from(filesById.get(fileId)));
		}
		return List.copyOf(result);
	}

	@Transactional
	public int cleanupExpiredTemporaryFiles() {
		Instant now = clock.instant();
		List<StoredFile> expiredFiles = storedFileRepository.findExpiredTemporaryFilesForUpdate(
				now,
				PageRequest.of(0, CLEANUP_BATCH_SIZE));
		int deleted = 0;
		for (StoredFile file : expiredFiles) {
			try {
				fileStorageService.delete(file.getStorageKey());
				file.markDeleted(now);
				file.recordPhysicalDeletionAttempt(now, true);
				deleted++;
			}
			catch (IOException | RuntimeException exception) {
				// Keep the file temporary so a later cleanup run can retry.
				cleanupFailureCounter.increment();
				log.warn(
						"Stored file cleanup failed fileId={}",
						file.getId(),
						exception);
			}
		}
		storedFileRepository.saveAll(expiredFiles.stream()
				.filter(file -> file.getStatus() == StoredFileStatus.DELETED)
				.toList());
		return deleted;
	}

	private void deletePhysical(StoredFile file) {
		try {
			fileStorageService.delete(file.getStorageKey());
		}
		catch (IOException exception) {
			throw new BusinessException(
					"FILE_STORAGE_ERROR",
					"Unable to delete uploaded file",
					HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Transactional
	public int cleanupDeletedFiles() {
		Instant now = clock.instant();
		List<StoredFile> pending = storedFileRepository.findPendingPhysicalDeletionForUpdate(
				PageRequest.of(0, CLEANUP_BATCH_SIZE));
		int deleted = 0;
		for (StoredFile file : pending) {
			try {
				fileStorageService.delete(file.getStorageKey());
				file.recordPhysicalDeletionAttempt(now, true);
				deleted++;
			}
			catch (IOException | RuntimeException exception) {
				file.recordPhysicalDeletionAttempt(now, false);
				cleanupFailureCounter.increment();
				log.warn("Pending physical file cleanup failed fileId={}", file.getId(), exception);
			}
		}
		storedFileRepository.saveAll(pending);
		return deleted;
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	private BusinessException invalidSelection() {
		return new BusinessException(
				"INVALID_FILE_SELECTION",
				"One or more files are unavailable, expired, owned by another user, or use another purpose",
				HttpStatus.CONFLICT);
	}
}
