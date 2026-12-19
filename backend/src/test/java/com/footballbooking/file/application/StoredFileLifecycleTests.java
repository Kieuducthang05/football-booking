package com.footballbooking.file.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.time.*;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;

import com.footballbooking.common.ratelimit.*;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.domain.*;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.storage.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class StoredFileLifecycleTests {
	private final StoredFileRepository repository = mock(StoredFileRepository.class);
	private final FileStorageService storage = mock(FileStorageService.class);
	private final ActivityRateLimitService limits = mock(ActivityRateLimitService.class);
	private final Instant now = Instant.parse("2026-10-03T00:00:00Z");
	private StoredFileService service;
	private final MockMultipartFile image = new MockMultipartFile("file", "image.jpg", "image/jpeg",
			new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 1});

	@BeforeEach
	void setup() throws Exception {
		CurrentUserProvider current = mock(CurrentUserProvider.class);
		when(current.requireUserId()).thenReturn(7L);
		var properties = new StoredFileProperties(DataSize.ofMegabytes(5), Duration.ofHours(24), List.of("jpg", "pdf"));
		when(storage.store(any())).thenReturn(new FileStorageService.StoredFile("new.jpg", "image/jpeg", 4));
		when(repository.saveAndFlush(any())).thenAnswer(call -> {
			StoredFile file = call.getArgument(0);
			ReflectionTestUtils.setField(file, "id", 42L);
			return file;
		});
		service = new StoredFileService(repository, storage, new StoredFileInspectionService(properties),
				properties, current, Clock.fixed(now, ZoneOffset.UTC), new SimpleMeterRegistry(),
				new UploadCleanupService(storage), limits);
	}

	@ParameterizedTest
	@EnumSource(StoredFilePurpose.class)
	void allUploadPurposesChargeSharedQuotaAtService(StoredFilePurpose purpose) throws Exception {
		service.upload(purpose, image);
		var order = inOrder(limits, storage);
		order.verify(limits).check(ActivityRateLimitAction.FILE_UPLOAD, 7L);
		if (purpose == StoredFilePurpose.POST_MEDIA) order.verify(limits).check(ActivityRateLimitAction.POST_UPLOAD, 7L);
		if (purpose == StoredFilePurpose.CHAT_ATTACHMENT) order.verify(limits).check(ActivityRateLimitAction.CHAT_UPLOAD, 7L);
		order.verify(storage).store(image);
	}

	@Test
	void exhaustedQuotaPreventsWrite() {
		doThrow(new ActivityRateLimitExceededException(60)).when(limits).check(ActivityRateLimitAction.FILE_UPLOAD, 7L);
		assertThatThrownBy(() -> service.upload(StoredFilePurpose.AVATAR, image))
				.isInstanceOf(ActivityRateLimitExceededException.class);
		verifyNoInteractions(storage, repository);
	}

	@Test
	void outerRollbackRemovesSuccessfullyUploadedFile() throws Exception {
		new TransactionTemplate(new TestTransactionManager()).executeWithoutResult(status -> {
			service.upload(StoredFilePurpose.STADIUM_COVER_IMAGE, image);
			status.setRollbackOnly();
		});
		verify(storage).delete("new.jpg");
	}

	@Test
	void failedImmediateDeletionIsRetriedByCleanup() throws Exception {
		StoredFile old = attachedFile();
		when(repository.findByIdForUpdate(42L)).thenReturn(Optional.of(old));
		when(repository.findPendingPhysicalDeletionForUpdate(any())).thenReturn(List.of(old));
		doThrow(new IOException("Storage temporarily unavailable")).doNothing().when(storage).delete("old.jpg");
		new TransactionTemplate(new TestTransactionManager()).executeWithoutResult(status ->
				service.retireAttachedFile(42L, 7L, StoredFilePurpose.AVATAR));
		assertThat(old.getStatus()).isEqualTo(StoredFileStatus.DELETED);
		assertThat(old.getPhysicalDeletedAt()).isNull();
		assertThat(service.cleanupDeletedFiles()).isEqualTo(1);
		assertThat(old.getPhysicalDeletedAt()).isEqualTo(now);
		verify(storage, times(2)).delete("old.jpg");
	}

	@Test
	void failedRetryRemainsPendingAndDoesNotStopOtherFiles() throws Exception {
		StoredFile failing = attachedFile();
		failing.markDeleted(now.minusSeconds(120));
		StoredFile working = StoredFile.temporary(7L, StoredFilePurpose.AVATAR, "working.jpg", "image/jpeg", 4,
				"working.jpg", "abc", now, now.plusSeconds(60));
		working.markDeleted(now);
		when(repository.findPendingPhysicalDeletionForUpdate(any())).thenReturn(List.of(failing, working));
		doThrow(new IOException("Storage failure")).when(storage).delete("old.jpg");
		assertThat(service.cleanupDeletedFiles()).isEqualTo(1);
		assertThat(failing.getPhysicalDeletedAt()).isNull();
		assertThat(failing.getUpdatedAt()).isEqualTo(now);
		assertThat(working.getPhysicalDeletedAt()).isEqualTo(now);
	}

	@Test
	void retirementRollbackDoesNotDeletePhysicalFile() throws Exception {
		StoredFile old = attachedFile();
		when(repository.findByIdForUpdate(42L)).thenReturn(Optional.of(old));
		new TransactionTemplate(new TestTransactionManager()).executeWithoutResult(status -> {
			service.retireAttachedFile(42L, 7L, StoredFilePurpose.AVATAR);
			status.setRollbackOnly();
		});
		verify(storage, never()).delete(any());
	}

	@Test
	void temporaryCleanupContinuesAfterRuntimeStorageFailureAndRetriesLater() throws Exception {
		StoredFile failing = StoredFile.temporary(7L, StoredFilePurpose.CHAT_ATTACHMENT,
				"failing.txt", "text/plain", 4, "failing.txt", "abc",
				now.minusSeconds(120), now.minusSeconds(60));
		StoredFile working = StoredFile.temporary(7L, StoredFilePurpose.CHAT_ATTACHMENT,
				"working.txt", "text/plain", 4, "working.txt", "abc",
				now.minusSeconds(120), now.minusSeconds(60));
		when(repository.findExpiredTemporaryFilesForUpdate(any(), any()))
				.thenReturn(List.of(failing, working), List.of(failing));
		doThrow(new IllegalStateException("Storage temporarily unavailable")).doNothing()
				.when(storage).delete("failing.txt");
		assertThat(service.cleanupExpiredTemporaryFiles()).isEqualTo(1);
		assertThat(failing.getStatus()).isEqualTo(StoredFileStatus.TEMPORARY);
		assertThat(failing.getPhysicalDeletedAt()).isNull();
		assertThat(working.getStatus()).isEqualTo(StoredFileStatus.DELETED);
		assertThat(working.getPhysicalDeletedAt()).isEqualTo(now);
		assertThat(service.cleanupExpiredTemporaryFiles()).isEqualTo(1);
		assertThat(failing.getStatus()).isEqualTo(StoredFileStatus.DELETED);
		assertThat(failing.getPhysicalDeletedAt()).isEqualTo(now);
		verify(storage, times(2)).delete("failing.txt");
		verify(storage).delete("working.txt");
	}

	private StoredFile attachedFile() {
		StoredFile file = StoredFile.temporary(7L, StoredFilePurpose.AVATAR, "old.jpg", "image/jpeg", 4,
				"old.jpg", "abc", now.minusSeconds(3600), now.plusSeconds(60));
		file.attach(now.minusSeconds(1800));
		ReflectionTestUtils.setField(file, "id", 42L);
		return file;
	}
}
