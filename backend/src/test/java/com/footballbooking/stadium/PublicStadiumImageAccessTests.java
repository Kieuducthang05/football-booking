package com.footballbooking.stadium;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.FileAccessService;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.stadium.application.StadiumCoverImageService;
import com.footballbooking.stadium.application.StadiumDiagramService;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

class PublicStadiumImageAccessTests {

	@Test
	void publicCoverRequiresAnActiveStadium() {
		StadiumRepository repository = mock(StadiumRepository.class);
		FileAccessService fileAccessService = mock(FileAccessService.class);
		when(repository.findByIdAndStatus(17L, StadiumStatus.ACTIVE)).thenReturn(Optional.empty());
		StadiumCoverImageService service = new StadiumCoverImageService(
				repository,
				mock(StoredFileService.class),
				fileAccessService,
				mock(CurrentUserProvider.class));

		assertThatThrownBy(() -> service.loadPublic(17L))
				.isInstanceOf(ResourceNotFoundException.class);

		verify(repository).findByIdAndStatus(17L, StadiumStatus.ACTIVE);
		verifyNoInteractions(fileAccessService);
	}

	@Test
	void publicDiagramRequiresAnActiveStadium() {
		StadiumRepository repository = mock(StadiumRepository.class);
		FileAccessService fileAccessService = mock(FileAccessService.class);
		when(repository.findByIdAndStatus(23L, StadiumStatus.ACTIVE)).thenReturn(Optional.empty());
		StadiumDiagramService service = new StadiumDiagramService(
				repository,
				mock(StoredFileService.class),
				fileAccessService,
				mock(CurrentUserProvider.class));

		assertThatThrownBy(() -> service.loadPublic(23L))
				.isInstanceOf(ResourceNotFoundException.class);

		verify(repository).findByIdAndStatus(23L, StadiumStatus.ACTIVE);
		verifyNoInteractions(fileAccessService);
	}
}
