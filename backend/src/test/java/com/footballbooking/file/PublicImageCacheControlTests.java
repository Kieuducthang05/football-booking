package com.footballbooking.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.footballbooking.file.api.PublicAvatarController;
import com.footballbooking.file.application.AuthorizedStoredFileContent;
import com.footballbooking.file.application.FileAccessService;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.stadium.api.PublicStadiumCoverImageController;
import com.footballbooking.stadium.api.PublicStadiumDiagramController;
import com.footballbooking.stadium.application.StadiumCoverImageService;
import com.footballbooking.stadium.application.StadiumDiagramService;
import com.footballbooking.storage.FileStorageService;

class PublicImageCacheControlTests {

	@Test
	void publicImagesMustBeRevalidatedBeforeUsingACachedResponse() {
		AuthorizedStoredFileContent content = imageContent();
		FileAccessService fileAccessService = mock(FileAccessService.class);
		StadiumCoverImageService coverService = mock(StadiumCoverImageService.class);
		StadiumDiagramService diagramService = mock(StadiumDiagramService.class);
		when(fileAccessService.loadPublicAvatar(11L)).thenReturn(content);
		when(coverService.loadPublic(12L)).thenReturn(content);
		when(diagramService.loadPublic(13L)).thenReturn(content);

		assertRevalidationRequired(new PublicAvatarController(fileAccessService).content(11L));
		assertRevalidationRequired(new PublicStadiumCoverImageController(coverService).content(12L));
		assertRevalidationRequired(new PublicStadiumDiagramController(diagramService).content(13L));
	}

	private void assertRevalidationRequired(ResponseEntity<?> response) {
		assertThat(response.getHeaders().getCacheControl())
				.contains("no-cache", "must-revalidate")
				.doesNotContain("max-age");
	}

	private AuthorizedStoredFileContent imageContent() {
		byte[] bytes = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
		StoredFileDescriptor descriptor = new StoredFileDescriptor(
				11L,
				7L,
				StoredFilePurpose.AVATAR,
				StoredFileStatus.ATTACHED,
				"avatar.jpg",
				"image/jpeg",
				bytes.length,
				"0123456789abcdef",
				null,
				null,
				null);
		return new AuthorizedStoredFileContent(
				descriptor,
				new FileStorageService.StoredFileContent(
						"avatar.jpg",
						"image/jpeg",
						bytes.length,
						new ByteArrayInputStream(bytes)));
	}
}
