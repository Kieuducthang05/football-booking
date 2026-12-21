package com.footballbooking.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.footballbooking.file.api.FileController;
import com.footballbooking.file.application.FileAccessService;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.owner.api.StadiumApplicationEvidenceController;
import com.footballbooking.owner.application.StadiumApplicationEvidenceService;
import com.footballbooking.owner.domain.EvidenceCategory;

class MissingUploadPartTests {
	private final StoredFileService files = mock(StoredFileService.class);
	private final FileAccessService access = mock(FileAccessService.class);
	private final StadiumApplicationEvidenceService evidence = mock(StadiumApplicationEvidenceService.class);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
			new FileController(files, access), new StadiumApplicationEvidenceController(evidence))
			.setControllerAdvice(new GlobalExceptionHandler()).build();

	@ParameterizedTest
	@CsvSource({"/api/files,false", "/api/files,true", "/api/stadium-application-files,false", "/api/stadium-application-files,true"})
	void missingOrMisnamedFilePartIsRejectedBeforeService(String path, boolean wrongPartName) throws Exception {
		var request = multipart(path).param("purpose", "AVATAR").param("category", "OTHER");
		if (wrongPartName) request.file(new MockMultipartFile("wrong-part", "private-name.txt", "text/plain", "private-content".getBytes()));
		var response = mvc.perform(request)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST_PARAMETER"))
				.andExpect(jsonPath("$.trace").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		assertThat(response).doesNotContain("private-name.txt", "private-content", "MissingServletRequestPartException");
		verifyNoInteractions(files, access, evidence);
	}

	@ParameterizedTest
	@CsvSource({"/api/files,201", "/api/stadium-application-files,200"})
	void correctlyNamedFileStillReachesUploadService(String path, int expectedStatus) throws Exception {
		var file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff});
		if (path.equals("/api/files")) when(files.upload(any(), any())).thenReturn(mock(StoredFileDescriptor.class));
		mvc.perform(multipart(path).file(file).param("purpose", "AVATAR").param("category", "OTHER"))
				.andExpect(status().is(expectedStatus));
		if (path.equals("/api/files")) verify(files).upload(eq(StoredFilePurpose.AVATAR), any());
		else verify(evidence).upload(any(), eq(EvidenceCategory.OTHER), isNull());
	}
}
