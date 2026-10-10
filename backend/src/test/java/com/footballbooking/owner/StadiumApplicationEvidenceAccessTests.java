package com.footballbooking.owner;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.owner.application.StadiumApplicationEvidenceService;
import com.footballbooking.owner.domain.*;
import com.footballbooking.owner.infrastructure.StadiumApplicationEvidenceRepository;
import com.footballbooking.storage.*;
import com.footballbooking.user.domain.*;
import com.footballbooking.user.infrastructure.UserRepository;

class StadiumApplicationEvidenceAccessTests {
	private final StadiumApplicationEvidenceRepository repository = mock(StadiumApplicationEvidenceRepository.class);
	private final UserRepository users = mock(UserRepository.class);
	private final CurrentUserProvider current = mock(CurrentUserProvider.class);
	private final FileStorageService storage = mock(FileStorageService.class);
	private final StadiumApplicationEvidenceService service = new StadiumApplicationEvidenceService(
			repository, users, current, storage, Clock.systemUTC(), new UploadCleanupService(storage),
			mock(ActivityRateLimitService.class));

	private User principal(UserRole role) {
		User user = mock(User.class);
		when(current.requireUserId()).thenReturn(7L);
		when(users.findById(7L)).thenReturn(Optional.of(user));
		when(user.getRole()).thenReturn(role);
		when(user.getId()).thenReturn(7L);
		return user;
	}

	private StadiumApplicationEvidence file(User uploader) {
		var evidence = StadiumApplicationEvidence.file(uploader, EvidenceCategory.OTHER, null,
				"private.pdf", "application/pdf", 4, "private-key.pdf");
		when(repository.findById(42L)).thenReturn(Optional.of(evidence));
		return evidence;
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"CUSTOMER", "OWNER"})
	void otherUsersCannotReadPhysicalEvidence(UserRole role) {
		principal(role);
		User uploader = mock(User.class);
		when(uploader.getId()).thenReturn(99L);
		file(uploader);
		var error = catchThrowableOfType(() -> service.load(42L), BusinessException.class);
		assertThat(error.getCode()).isEqualTo("EVIDENCE_ACCESS_DENIED");
		verifyNoInteractions(storage);
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"CUSTOMER", "ADMIN"})
	void uploaderOrAdministratorCanReadFile(UserRole role) throws Exception {
		User user = principal(role);
		file(role == UserRole.ADMIN ? mock(User.class) : user);
		var content = new FileStorageService.StoredFileContent("private.pdf", "application/pdf", 4,
				new ByteArrayInputStream(new byte[4]));
		when(storage.load("private-key.pdf")).thenReturn(content);
		assertThat(service.load(42L)).isSameAs(content);
		verify(storage).load("private-key.pdf");
	}

	@Test
	void deletedEvidenceIsUnavailableEvenToAdministrator() {
		file(principal(UserRole.ADMIN)).markDeleted();
		assertThatThrownBy(() -> service.load(42L)).isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(storage);
	}

	@Test
	void missingEvidenceDoesNotReadStorage() {
		principal(UserRole.ADMIN);
		when(repository.findById(42L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.load(42L)).isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(storage);
	}

	@Test
	void linkEvidenceDoesNotTriggerServerSideFetch() {
		User user = principal(UserRole.CUSTOMER);
		when(repository.findById(42L)).thenReturn(Optional.of(StadiumApplicationEvidence.link(
				user, EvidenceCategory.OTHER, null, "https://example.test/document")));
		assertThatThrownBy(() -> service.load(42L)).isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(storage);
	}

	@Test
	void storageFailureDoesNotExposeInternalPath() throws Exception {
		file(principal(UserRole.CUSTOMER));
		when(storage.load("private-key.pdf")).thenThrow(new IOException("internal-secret-storage-path"));
		var error = catchThrowableOfType(() -> service.load(42L), ResourceNotFoundException.class);
		assertThat(error.toString()).doesNotContain("internal-secret-storage-path");
		assertThat(error.getCause()).isNull();
	}
}
