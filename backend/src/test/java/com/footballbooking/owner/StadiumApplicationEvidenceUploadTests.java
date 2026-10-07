package com.footballbooking.owner;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.ratelimit.*;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.owner.application.StadiumApplicationEvidenceService;
import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.infrastructure.StadiumApplicationEvidenceRepository;
import com.footballbooking.storage.*;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

class StadiumApplicationEvidenceUploadTests {
	private final StadiumApplicationEvidenceRepository repository = mock(StadiumApplicationEvidenceRepository.class);
	private final FileStorageService storage = mock(FileStorageService.class);
	private final ActivityRateLimitService limits = mock(ActivityRateLimitService.class);
	private StadiumApplicationEvidenceService service;
	private final MockMultipartFile file = new MockMultipartFile("file", "evidence.pdf", "application/pdf", "%PDF-test".getBytes());

	@BeforeEach
	void setup() throws Exception {
		UserRepository users = mock(UserRepository.class);
		CurrentUserProvider current = mock(CurrentUserProvider.class);
		User user = mock(User.class);
		when(current.requireUserId()).thenReturn(7L);
		when(users.findById(7L)).thenReturn(Optional.of(user));
		when(user.getId()).thenReturn(7L);
		when(user.isActive()).thenReturn(true);
		when(user.getRole()).thenReturn(UserRole.CUSTOMER);
		when(storage.store(any())).thenReturn(new FileStorageService.StoredFile("new.pdf", "application/pdf", 9));
		when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		service = new StadiumApplicationEvidenceService(repository, users, current, storage,
				Clock.systemUTC(), new UploadCleanupService(storage), limits);
	}

	@Test
	void rejectsLongTitleBeforeWritingFile() {
		assertThatThrownBy(() -> service.upload(file, EvidenceCategory.OTHER, "x".repeat(151)))
				.isInstanceOf(BusinessException.class);
		verifyNoInteractions(storage, repository);
	}

	@Test
	void rejectsLongFilenameBeforeWritingFile() {
		var longName = new MockMultipartFile("file", "x".repeat(256) + ".pdf", "application/pdf", "%PDF-test".getBytes());
		assertThatThrownBy(() -> service.upload(longName, EvidenceCategory.OTHER, null))
				.isInstanceOf(BusinessException.class);
		verifyNoInteractions(storage, repository);
	}

	@Test
	void removesPhysicalFileWhenPersistenceFails() throws Exception {
		when(repository.saveAndFlush(any())).thenThrow(new IllegalStateException("DB failure"));
		assertThatThrownBy(() -> service.upload(file, EvidenceCategory.OTHER, null))
				.isInstanceOf(IllegalStateException.class);
		verify(storage).delete("new.pdf");
	}

	@Test
	void removesUploadWhenOuterTransactionRollsBack() throws Exception {
		TransactionTemplate transactions = new TransactionTemplate(new TestTransactionManager());
		transactions.executeWithoutResult(status -> {
			service.upload(file, EvidenceCategory.OTHER, null);
			status.setRollbackOnly();
		});
		verify(storage).delete("new.pdf");
	}

	@Test
	void retainsFileOnCommitAndChargesSharedUploadQuota() throws Exception {
		new TransactionTemplate(new TestTransactionManager()).executeWithoutResult(status ->
				service.upload(file, EvidenceCategory.OTHER, null));
		verify(limits).check(ActivityRateLimitAction.FILE_UPLOAD, 7L);
		verify(storage, never()).delete(any());
	}

	@Test
	void quotaRejectionPreventsStorageWrite() {
		doThrow(new ActivityRateLimitExceededException(60)).when(limits).check(ActivityRateLimitAction.FILE_UPLOAD, 7L);
		assertThatThrownBy(() -> service.upload(file, EvidenceCategory.OTHER, null))
				.isInstanceOf(ActivityRateLimitExceededException.class);
		verifyNoInteractions(storage, repository);
	}
}
