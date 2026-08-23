package com.footballbooking.stadium;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class StadiumIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private StadiumRepository stadiumRepository;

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

	@Autowired
	private StoredFileRepository storedFileRepository;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		stadiumRepository.deleteAllInBatch();
		storedFileRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void ownerCanUploadPublishAndRemoveStadiumCoverImage() throws Exception {
		User owner = createUser("cover-owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);
		long stadiumId = createStadium(owner, StadiumStatus.ACTIVE);
		byte[] imageBytes = pngBytes();
		MockMultipartFile image = new MockMultipartFile(
				"image", "stadium.png", "image/png", imageBytes);

		mockMvc.perform(multipart(HttpMethod.PUT, "/api/owner/stadiums/{id}/cover-image", stadiumId)
				.file(image)
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.coverImageUrl")
						.value(org.hamcrest.Matchers.startsWith(
								"/api/public/stadiums/" + stadiumId + "/cover-image?v=")));

		mockMvc.perform(get("/api/public/stadiums/{id}/cover-image", stadiumId))
				.andExpect(status().isOk())
				.andExpect(content().contentType("image/png"))
				.andExpect(content().bytes(imageBytes));

		mockMvc.perform(get("/api/stadiums")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].imageUrl")
						.value(org.hamcrest.Matchers.containsString(
								"/api/public/stadiums/" + stadiumId + "/cover-image")));
		mockMvc.perform(get("/api/stadiums/{id}", stadiumId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.imageUrls.length()").value(1));

		mockMvc.perform(delete("/api/owner/stadiums/{id}/cover-image", stadiumId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		assertThat(stadiumRepository.findById(stadiumId).orElseThrow().getCoverImageFileId())
				.isNull();
		assertThat(storedFileRepository.findAll()).singleElement()
				.extracting(file -> file.getStatus())
				.isEqualTo(StoredFileStatus.DELETED);
		mockMvc.perform(get("/api/public/stadiums/{id}/cover-image", stadiumId))
				.andExpect(status().isNotFound());
	}

	@Test
	void ownerCanUploadPublishAndRemoveStadiumDiagram() throws Exception {
		User owner = createUser("diagram-owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);
		long stadiumId = createStadium(owner, StadiumStatus.ACTIVE);
		byte[] imageBytes = pngBytes();
		MockMultipartFile image = new MockMultipartFile(
				"image", "stadium-diagram.png", "image/png", imageBytes);

		mockMvc.perform(multipart(HttpMethod.PUT, "/api/owner/stadiums/{id}/diagram", stadiumId)
				.file(image)
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.diagramImageUrl")
						.value(org.hamcrest.Matchers.startsWith(
								"/api/public/stadiums/" + stadiumId + "/diagram?v=")));

		mockMvc.perform(get("/api/public/stadiums/{id}/diagram", stadiumId))
				.andExpect(status().isOk())
				.andExpect(content().contentType("image/png"))
				.andExpect(content().bytes(imageBytes));
		mockMvc.perform(get("/api/stadiums/{id}", stadiumId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.diagramImageUrl")
						.value(org.hamcrest.Matchers.containsString(
								"/api/public/stadiums/" + stadiumId + "/diagram")));

		mockMvc.perform(delete("/api/owner/stadiums/{id}/diagram", stadiumId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		assertThat(stadiumRepository.findById(stadiumId).orElseThrow().getDiagramImageFileId())
				.isNull();
		assertThat(storedFileRepository.findAll()).singleElement()
				.extracting(file -> file.getStatus())
				.isEqualTo(StoredFileStatus.DELETED);
		mockMvc.perform(get("/api/public/stadiums/{id}/diagram", stadiumId))
				.andExpect(status().isNotFound());
	}

	@Test
	void ownerCanReadUpdateChangeStatusAndDeactivateOwnStadium() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);

		long stadiumId = createStadium(owner, StadiumStatus.ACTIVE);
		Stadium created = stadiumRepository.findById(stadiumId).orElseThrow();
		assertThat(created.getOwner().getId()).isEqualTo(owner.getId());
		assertThat(created.getName()).isEqualTo("Central Football Stadium");
		assertThat(created.getDistrict()).isNull();
		assertThat(created.getPhone()).isEqualTo("+84901234567");
		assertThat(created.getStatus()).isEqualTo(StadiumStatus.ACTIVE);

		mockMvc.perform(get("/api/owner/stadiums")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(stadiumId));

		mockMvc.perform(get("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ownerId").value(owner.getId()));

		mockMvc.perform(put("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validUpdateJson()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Updated Stadium"))
				.andExpect(jsonPath("$.phone").value("+84987654321"));

		mockMvc.perform(patch("/api/owner/stadiums/{id}/status", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"INACTIVE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INACTIVE"));

		mockMvc.perform(patch("/api/owner/stadiums/{id}/status", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"ACTIVE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"));

		mockMvc.perform(delete("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		assertThat(stadiumRepository.findById(stadiumId)).isPresent();
		assertThat(stadiumRepository.findById(stadiumId).orElseThrow().getStatus())
				.isEqualTo(StadiumStatus.INACTIVE);
	}

	@Test
	void ownerCannotAccessOrMutateAnotherOwnersStadium() throws Exception {
		User firstOwner = createUser("first-owner@example.com", UserRole.OWNER);
		User secondOwner = createUser("second-owner@example.com", UserRole.OWNER);
		long stadiumId = createStadium(firstOwner, StadiumStatus.ACTIVE);
		String secondToken = tokenService.createAccessToken(secondOwner);

		mockMvc.perform(get("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validUpdateJson()))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/owner/stadiums/{id}/status", stadiumId)
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"ACTIVE\"}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(multipart(HttpMethod.PUT, "/api/owner/stadiums/{id}/cover-image", stadiumId)
				.file(new MockMultipartFile(
						"image", "stadium.png", "image/png", pngBytes()))
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());

		assertThat(stadiumRepository.findById(stadiumId).orElseThrow().getStatus())
				.isEqualTo(StadiumStatus.ACTIVE);
	}

	@Test
	void directStadiumCreationEndpointIsRemovedAndOwnerApiRemainsProtected() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		User owner = createUser("owner@example.com", UserRole.OWNER);
		User ownerStaff = createUser("staff@example.com", UserRole.OWNER_STAFF);
		User admin = createUser("admin@example.com", UserRole.ADMIN);
		String customerToken = tokenService.createAccessToken(customer);
		String adminToken = tokenService.createAccessToken(admin);
		long legacyPendingStadiumId = createStadium(owner, StadiumStatus.PENDING_APPROVAL);

		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/owner/stadiums")
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/owner/stadiums")
				.header("Authorization", bearer(tokenService.createAccessToken(ownerStaff)))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/owner/stadiums")
				.header("Authorization", bearer(tokenService.createAccessToken(owner)))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isMethodNotAllowed());

		mockMvc.perform(get("/api/owner/stadiums"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(patch("/api/admin/stadiums/{id}/approve", legacyPendingStadiumId)
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/admin/stadiums/{id}/reject", legacyPendingStadiumId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"Legacy moderation is retired\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void authenticatedSearchReturnsOnlyActiveStadiumsAndDetailRemainsPublic() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);
		long activeId = createStadium(owner, StadiumStatus.ACTIVE);
		long inactiveId = createStadium(owner, StadiumStatus.INACTIVE);

		mockMvc.perform(get("/api/stadiums")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(activeId))
				.andExpect(jsonPath("$.content[0].status").doesNotExist())
				.andExpect(jsonPath("$.content[0].ownerId").doesNotExist());

		mockMvc.perform(get("/api/stadiums/{id}", activeId))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/stadiums/{id}", inactiveId))
				.andExpect(status().isNotFound());
	}

	@Test
	void migrationCreatesOwnerForeignKeyAndRequiredIndexes() {
		Integer foreignKeyCount = jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM information_schema.table_constraints
				WHERE table_schema = 'public'
				  AND table_name = 'stadiums'
				  AND constraint_name = 'fk_stadiums_owner'
				  AND constraint_type = 'FOREIGN KEY'
				""", Integer.class);
		List<Map<String, Object>> indexes = jdbcTemplate.queryForList("""
				SELECT indexname
				FROM pg_indexes
				WHERE schemaname = 'public' AND tablename = 'stadiums'
				""");

		assertThat(foreignKeyCount).isEqualTo(1);
		assertThat(indexes).extracting(row -> row.get("indexname"))
				.contains(
						"idx_stadiums_owner_id",
						"idx_stadiums_city_district_status",
						"idx_stadiums_status");
	}

	private User createUser(String email, UserRole role) {
		User user = User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				"Test User");
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private long createStadium(User owner, StadiumStatus status) {
		return stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				"Central Football Stadium",
				"Open every day",
				"123 Nguyen Hue",
				"Ben Nghe",
				null,
				"Ho Chi Minh City",
				"+84901234567",
				status)).getId();
	}

	private String validUpdateJson() {
		return """
				{
				  "name":"Updated Stadium",
				  "description":"New description",
				  "address":"456 Le Loi",
				  "ward":"Ben Thanh",
				  "city":"Ho Chi Minh City",
				  "phone":"0987 654 321"
				}
				""";
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private byte[] pngBytes() {
		return new byte[] {
				(byte) 0x89, 'P', 'N', 'G', '\r', '\n', (byte) 0x1a, '\n',
				0x00, 0x00, 0x00, 0x0d
		};
	}
}
