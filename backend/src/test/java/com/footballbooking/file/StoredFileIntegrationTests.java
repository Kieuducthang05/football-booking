package com.footballbooking.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFile;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.storage.FileStorageService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class StoredFileIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private StoredFileRepository storedFileRepository;

	@Autowired
	private StoredFileService storedFileService;

	@Autowired
	private FileStorageService fileStorageService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		cleanDatabase();
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void unicodeDownloadNameUsesAnAsciiHeaderAndRoundTripsToTheOriginalName() throws Exception {
		User uploader = createUser("unicode-file@example.com", "Unicode Uploader");
		String token = tokenService.createAccessToken(uploader);
		String fileName = "hồ-sơ-sân.txt";
		long id = upload(token, fileName, "text/plain", "Evidence".getBytes(),
				"CHAT_ATTACHMENT", 201).get("id").asLong();
		var response = mockMvc.perform(get("/api/files/{id}/content", id)
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andReturn().getResponse();
		String disposition = response.getHeader("Content-Disposition");
		assertThat(disposition).isNotNull();
		assertThat(disposition.chars().allMatch(value -> value >= 32 && value < 127)).isTrue();
		assertThat(org.springframework.http.ContentDisposition.parse(disposition).getFilename())
				.isEqualTo(fileName);
	}

	@Test
	void uploaderCanReadMetadataAndContentButAnotherUserCannotEnumerateIt() throws Exception {
		User uploader = createUser("file-uploader@example.com", "File Uploader");
		User other = createUser("file-other@example.com", "Other User");
		String uploaderToken = tokenService.createAccessToken(uploader);
		String otherToken = tokenService.createAccessToken(other);

		JsonNode uploaded = upload(
				uploaderToken,
				"pitch.webp",
				"image/webp",
				webpBytes(),
				"POST_MEDIA",
				201);
		long fileId = uploaded.get("id").asLong();

		assertThat(uploaded.get("purpose").asText()).isEqualTo("POST_MEDIA");
		assertThat(uploaded.get("status").asText()).isEqualTo("TEMPORARY");
		assertThat(uploaded.get("contentType").asText()).isEqualTo("image/webp");
		assertThat(uploaded.get("checksumSha256").asText()).hasSize(64);
		assertThat(uploaded.get("contentUrl").asText())
				.isEqualTo("/api/files/" + fileId + "/content");

		mockMvc.perform(get("/api/files/{id}", fileId)
				.header("Authorization", bearer(uploaderToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(fileId));
		mockMvc.perform(get("/api/files/{id}/content", fileId)
				.header("Authorization", bearer(uploaderToken)))
				.andExpect(status().isOk())
				.andExpect(content().contentType("image/webp"))
				.andExpect(content().bytes(webpBytes()));

		mockMvc.perform(get("/api/files/{id}", fileId)
				.header("Authorization", bearer(otherToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/files/{id}/content", fileId)
				.header("Authorization", bearer(otherToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/files/{id}", fileId)
				.header("Authorization", bearer(otherToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	void validatesMagicBytesExtensionAndFiveMegabyteLimit() throws Exception {
		User uploader = createUser("file-validation@example.com", "File Validation");
		String token = tokenService.createAccessToken(uploader);

		upload(token, "valid.jpg", "application/octet-stream", jpegBytes(), "AVATAR", 201);
		upload(token, "valid.png", "image/png", pngBytes(), "POST_MEDIA", 201);
		long pdfId = upload(
				token,
				"rules.pdf",
				"application/pdf",
				"%PDF-1.7\nsafe".getBytes(),
				"CHAT_ATTACHMENT",
				201).get("id").asLong();
		upload(
				token,
				"notes.txt",
				"text/plain",
				"Safe plain text".getBytes(),
				"CHAT_ATTACHMENT",
				201);
		mockMvc.perform(get("/api/files/{id}/content", pdfId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(content().contentType("application/pdf"))
				.andExpect(header().string(
						"Content-Disposition",
						org.hamcrest.Matchers.startsWith("attachment;")));
		JsonNode executable = upload(
				token,
				"payload.exe",
				"application/octet-stream",
				new byte[] {'M', 'Z', 0x00, 0x01},
				"CHAT_ATTACHMENT",
				400);
		assertThat(executable.get("code").asText()).isEqualTo("INVALID_STORED_FILE");
		JsonNode invalid = upload(
				token,
				"spoofed.png",
				"image/png",
				"not an image".getBytes(),
				"POST_MEDIA",
				400);
		assertThat(invalid.get("code").asText()).isEqualTo("INVALID_STORED_FILE");

		byte[] oversized = new byte[5 * 1024 * 1024 + 1];
		System.arraycopy(pngBytes(), 0, oversized, 0, pngBytes().length);
		JsonNode tooLarge = upload(
				token,
				"large.png",
				"image/png",
				oversized,
				"POST_MEDIA",
				400);
		assertThat(tooLarge.get("code").asText()).isEqualTo("INVALID_STORED_FILE");
	}

	@Test
	void onlyTemporaryOwnedFilesWithTheExpectedPurposeCanBeAttached() throws Exception {
		User uploader = createUser("file-attach@example.com", "File Attach");
		User other = createUser("file-attach-other@example.com", "Other");
		String uploaderToken = tokenService.createAccessToken(uploader);
		String otherToken = tokenService.createAccessToken(other);
		long postMediaId = upload(
				uploaderToken,
				"post.png",
				"image/png",
				pngBytes(),
				"POST_MEDIA",
				201).get("id").asLong();
		long avatarId = upload(
				uploaderToken,
				"avatar.jpg",
				"image/jpeg",
				jpegBytes(),
				"AVATAR",
				201).get("id").asLong();

		List<StoredFileDescriptor> attached = storedFileService.attachOwnedTemporaryFiles(
				uploader.getId(),
				StoredFilePurpose.POST_MEDIA,
				List.of(postMediaId));
		assertThat(attached).singleElement().satisfies(file -> {
			assertThat(file.status()).isEqualTo(StoredFileStatus.ATTACHED);
			assertThat(file.expiresAt()).isNull();
			assertThat(file.attachedAt()).isNotNull();
		});

		org.assertj.core.api.Assertions.assertThatThrownBy(() ->
				storedFileService.attachOwnedTemporaryFiles(
						other.getId(),
						StoredFilePurpose.AVATAR,
						List.of(avatarId)))
				.hasMessageContaining("owned by another user");
		org.assertj.core.api.Assertions.assertThatThrownBy(() ->
				storedFileService.attachOwnedTemporaryFiles(
						uploader.getId(),
						StoredFilePurpose.POST_MEDIA,
						List.of(avatarId)))
				.hasMessageContaining("another purpose");

		// Once attached, a feature policy must authorize access. Ownership alone
		// no longer bypasses the post/message visibility rules.
		mockMvc.perform(get("/api/files/{id}/content", postMediaId)
				.header("Authorization", bearer(uploaderToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/files/{id}/content", postMediaId)
				.header("Authorization", bearer(otherToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	void ownerCanDeleteTemporaryFileAndCleanupRemovesExpiredRowsFromStorage() throws Exception {
		User uploader = createUser("file-cleanup@example.com", "File Cleanup");
		String token = tokenService.createAccessToken(uploader);
		long deletedId = upload(
				token,
				"delete.png",
				"image/png",
				pngBytes(),
				"POST_MEDIA",
				201).get("id").asLong();

		mockMvc.perform(delete("/api/files/{id}", deletedId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());
		assertThat(storedFileRepository.findById(deletedId).orElseThrow().getStatus())
				.isEqualTo(StoredFileStatus.DELETED);
		mockMvc.perform(get("/api/files/{id}", deletedId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNotFound());

		long expiredId = upload(
				token,
				"expired.jpg",
				"image/jpeg",
				jpegBytes(),
				"CHAT_ATTACHMENT",
				201).get("id").asLong();
		jdbcTemplate.update(
				"update stored_files set expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' where id = ?",
				expiredId);

		assertThat(storedFileService.cleanupExpiredTemporaryFiles()).isEqualTo(1);
		assertThat(storedFileRepository.findById(expiredId).orElseThrow().getStatus())
				.isEqualTo(StoredFileStatus.DELETED);
	}

	@Test
	void retriesLegacyDeletedRowsAndLeavesTemporaryFilesIntact() throws Exception {
		User user = createUser("physical-cleanup@example.com", "Physical Cleanup");
		String token = tokenService.createAccessToken(user);
		long deletedId = upload(token, "old.jpg", "image/jpeg", jpegBytes(), "AVATAR", 201)
				.get("id").asLong();
		long temporaryId = upload(token, "active.jpg", "image/jpeg", jpegBytes(), "AVATAR", 201)
				.get("id").asLong();
		StoredFile deleted = storedFileRepository.findById(deletedId).orElseThrow();
		jdbcTemplate.update("update stored_files set status = 'DELETED', deleted_at = CURRENT_TIMESTAMP where id = ?", deletedId);

		assertThat(storedFileService.cleanupDeletedFiles()).isEqualTo(1);
		assertThat(storedFileRepository.findById(deletedId).orElseThrow().getPhysicalDeletedAt()).isNotNull();
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> fileStorageService.load(deleted.getStorageKey()))
				.isInstanceOf(IOException.class);
		StoredFile temporary = storedFileRepository.findById(temporaryId).orElseThrow();
		assertThat(temporary.getStatus()).isEqualTo(StoredFileStatus.TEMPORARY);
		try (var content = fileStorageService.load(temporary.getStorageKey()).inputStream()) {
			assertThat(content.readAllBytes()).isEqualTo(jpegBytes());
		}
		assertThat(storedFileService.cleanupDeletedFiles()).isZero();
	}

	private JsonNode upload(
			String token,
			String name,
			String contentType,
			byte[] bytes,
			String purpose,
			int expectedStatus) throws Exception {
		MockMultipartFile file = new MockMultipartFile("file", name, contentType, bytes);
		String response = mockMvc.perform(multipart("/api/files")
				.file(file)
				.param("purpose", purpose)
				.header("Authorization", bearer(token)))
				.andExpect(status().is(expectedStatus))
				.andReturn()
				.getResponse()
				.getContentAsString();
		return objectMapper.readTree(response);
	}

	private User createUser(String email, String name) {
		return userRepository.saveAndFlush(User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				name));
	}

	private void cleanDatabase() {
		for (StoredFile file : storedFileRepository.findAll()) {
			try {
				fileStorageService.delete(file.getStorageKey());
			}
			catch (IOException ignored) {
				// A delete/cleanup test may already have removed the physical file.
			}
		}
		storedFileRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private byte[] jpegBytes() {
		return new byte[] {
				(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0,
				0x00, 0x10, 'J', 'F', 'I', 'F'
		};
	}

	private byte[] pngBytes() {
		return new byte[] {
				(byte) 0x89, 'P', 'N', 'G', '\r', '\n', (byte) 0x1a, '\n',
				0x00, 0x00, 0x00, 0x0d
		};
	}

	private byte[] webpBytes() {
		return new byte[] {
				'R', 'I', 'F', 'F', 0x04, 0x00, 0x00, 0x00,
				'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
		};
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
