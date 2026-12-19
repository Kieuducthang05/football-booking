package com.footballbooking.owner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.footballbooking.owner.application.StadiumApplicationEvidenceService;
import com.footballbooking.owner.domain.*;
import com.footballbooking.owner.infrastructure.StadiumApplicationEvidenceRepository;
import com.footballbooking.storage.FileStorageService;
import com.footballbooking.storage.UploadCleanupService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;

class StadiumApplicationEvidenceCleanupTests {
	private final Instant now = Instant.parse("2026-10-10T00:00:00Z");
	private final StadiumApplicationEvidenceRepository repository = mock(StadiumApplicationEvidenceRepository.class);
	private final FileStorageService storage = mock(FileStorageService.class);
	private final StadiumApplicationEvidenceService service = new StadiumApplicationEvidenceService(
			repository, mock(UserRepository.class), mock(CurrentUserProvider.class), storage,
			Clock.fixed(now, ZoneOffset.UTC), new UploadCleanupService(storage), mock(ActivityRateLimitService.class));

	private StadiumApplicationEvidence file(String key) {
		return StadiumApplicationEvidence.file(mock(User.class), EvidenceCategory.OTHER, null,
				"evidence.pdf", "application/pdf", 10, key);
	}

	@Test
	void selectsOneBoundedLockedBatchAndDeletesOnlyReturnedFiles() throws Exception {
		var evidence = file("expired.pdf");
		when(repository.findExpiredTemporaryForUpdate(now.minusSeconds(86400), PageRequest.of(0, 100)))
				.thenReturn(List.of(evidence));
		assertThat(service.deleteExpiredTemporaryFiles()).isEqualTo(1);
		verify(repository).findExpiredTemporaryForUpdate(now.minusSeconds(86400), PageRequest.of(0, 100));
		verify(storage).delete("expired.pdf");
		verifyNoMoreInteractions(storage);
		assertThat(evidence.getStatus()).isEqualTo(EvidenceStatus.DELETED);
		verify(repository).save(evidence);
	}

	@Test
	void failedPhysicalDeletionRemainsTemporaryAndOtherFilesContinue() throws Exception {
		var failed = file("failed.pdf");
		var success = file("success.pdf");
		when(repository.findExpiredTemporaryForUpdate(any(), any())).thenReturn(List.of(failed, success));
		doThrow(new IOException("storage unavailable")).when(storage).delete("failed.pdf");
		assertThat(service.deleteExpiredTemporaryFiles()).isEqualTo(1);
		assertThat(failed.getStatus()).isEqualTo(EvidenceStatus.TEMPORARY);
		assertThat(success.getStatus()).isEqualTo(EvidenceStatus.DELETED);
		verify(repository, never()).save(failed);
		verify(repository).save(success);
	}

	@Test
	void runtimeStorageFailureDoesNotBlockOtherEvidenceAndCanBeRetried() throws Exception {
		var failed = file("failed.pdf");
		var success = file("success.pdf");
		when(repository.findExpiredTemporaryForUpdate(any(), any()))
				.thenReturn(List.of(failed, success), List.of(failed));
		doThrow(new IllegalStateException("storage unavailable")).doNothing()
				.when(storage).delete("failed.pdf");
		assertThat(service.deleteExpiredTemporaryFiles()).isEqualTo(1);
		assertThat(failed.getStatus()).isEqualTo(EvidenceStatus.TEMPORARY);
		assertThat(success.getStatus()).isEqualTo(EvidenceStatus.DELETED);
		verify(repository, never()).save(failed);
		verify(repository).save(success);
		assertThat(service.deleteExpiredTemporaryFiles()).isEqualTo(1);
		assertThat(failed.getStatus()).isEqualTo(EvidenceStatus.DELETED);
		verify(storage, times(2)).delete("failed.pdf");
		verify(repository).save(failed);
	}

	@Test
	void databaseFailureIsPropagatedInsteadOfBeingTreatedAsStorageFailure() {
		var evidence = file("expired.pdf");
		var failure = new IllegalStateException("database unavailable");
		when(repository.findExpiredTemporaryForUpdate(any(), any())).thenReturn(List.of(evidence));
		when(repository.save(evidence)).thenThrow(failure);
		assertThatThrownBy(service::deleteExpiredTemporaryFiles).isSameAs(failure);
	}

	@Test
	void emptyBatchDoesNotTouchStorage() {
		when(repository.findExpiredTemporaryForUpdate(any(), any())).thenReturn(List.of());
		assertThat(service.deleteExpiredTemporaryFiles()).isZero();
		verifyNoInteractions(storage);
	}

	@Test
	void cleanupAndAttachmentQueriesBothDeclareWriteLocks() throws Exception {
		assertThat(StadiumApplicationEvidenceRepository.class
				.getMethod("findExpiredTemporaryForUpdate", Instant.class, Pageable.class)
				.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
		assertThat(StadiumApplicationEvidenceRepository.class
				.getMethod("findTemporaryByIdAndOwnerForUpdate", Long.class, Long.class)
				.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
	}
}
