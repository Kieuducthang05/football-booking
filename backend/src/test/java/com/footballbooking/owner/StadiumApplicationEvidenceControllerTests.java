package com.footballbooking.owner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;

import com.footballbooking.owner.api.StadiumApplicationEvidenceController;
import com.footballbooking.owner.application.StadiumApplicationEvidenceService;
import com.footballbooking.storage.FileStorageService;

class StadiumApplicationEvidenceControllerTests {

	@Test
	void evidenceDownloadUsesAttachmentAndDefensiveHeaders() {
		StadiumApplicationEvidenceService evidenceService = mock(StadiumApplicationEvidenceService.class);
		when(evidenceService.load(42L)).thenReturn(new FileStorageService.StoredFileContent(
				"evidence.pdf",
				"application/pdf",
				4,
				new ByteArrayInputStream(new byte[] {'%', 'P', 'D', 'F'})));
		StadiumApplicationEvidenceController controller =
				new StadiumApplicationEvidenceController(evidenceService);

		ResponseEntity<InputStreamResource> response = controller.content(42L);

		assertThat(response.getHeaders().getContentDisposition().getType()).isEqualTo("attachment");
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
		assertThat(response.getHeaders().getContentType().toString()).isEqualTo("application/pdf");
	}
}
