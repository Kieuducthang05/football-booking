package com.footballbooking.owner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.owner.domain.OwnerRequest;
import com.footballbooking.owner.domain.OwnerRequestStatus;
import com.footballbooking.owner.infrastructure.OwnerRequestRepository;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class OwnerRequestIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private OwnerRequestRepository ownerRequestRepository;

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

	private ExecutorService executor;

	@BeforeEach
	void cleanDatabase() {
		stadiumRepository.deleteAllInBatch();
		ownerRequestRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		executor = Executors.newFixedThreadPool(2);
	}

	@AfterEach
	void cleanUp() {
		executor.shutdownNow();
		stadiumRepository.deleteAllInBatch();
		ownerRequestRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void customerCanSubmitAndReadANormalizedRequest() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);

		mockMvc.perform(post("/api/owner-requests")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.userId").value(customer.getId()))
				.andExpect(jsonPath("$.businessName").value("Football Center"))
				.andExpect(jsonPath("$.contactPhone").value("+84901234567"))
				.andExpect(jsonPath("$.verificationDocuments[0]")
						.value("https://files.example.com/business-license.pdf"))
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.reviewedBy").doesNotExist());

		mockMvc.perform(get("/api/owner-requests/me")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING"));
	}

	@Test
	void extendedOwnerRequestDoesNotRequireDistrict() throws Exception {
		User customer = createUser("extended-customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);

		mockMvc.perform(post("/api/owner-requests")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "businessName":"Football Center",
						  "contactPhone":"0901234567",
						  "representativeName":"Test Customer",
						  "contactEmail":"customer@example.com",
						  "addressLine":"123 Nguyen Hue",
						  "ward":"Ben Nghe",
						  "city":"Ho Chi Minh City",
						  "googleMapsUrl":"https://maps.google.com/?q=football",
						  "verificationDocuments":[],
						  "evidences":[{
						    "sourceType":"LINK",
						    "category":"BUSINESS_LICENSE",
						    "externalUrl":"https://files.example.com/business-license.pdf"
						  }]
						}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.city").value("Ho Chi Minh City"));

		OwnerRequest saved = ownerRequestRepository.findAll().getFirst();
		assertThat(saved.getDistrict()).isNull();
	}

	@Test
	void invalidOrIncompleteVerificationProfileIsRejected() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);

		List<String> payloads = List.of(
				"""
				{"businessName":"Football Center","contactPhone":"0901234567","verificationDocuments":[]}
				""",
				"""
				{"businessName":"Football Center","contactPhone":"bad-phone","verificationDocuments":["https://files.example.com/license.pdf"]}
				""",
				"""
				{"businessName":"Football Center","contactPhone":"0901234567","verificationDocuments":["http://files.example.com/license.pdf"]}
				""");

		for (String payload : payloads) {
			mockMvc.perform(post("/api/owner-requests")
					.header("Authorization", bearer(token))
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		}
	}

	@Test
	void onlyOnePendingRequestCanExistAndFinishedRequestsMayBeResubmitted() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);
		createRequest(token);

		mockMvc.perform(post("/api/owner-requests")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNER_REQUEST_PENDING_EXISTS"));

		mockMvc.perform(patch("/api/owner-requests/me/cancel")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		createRequest(token);
		assertThat(ownerRequestRepository.findAll())
				.extracting(OwnerRequest::getStatus)
				.containsExactlyInAnyOrder(OwnerRequestStatus.CANCELLED, OwnerRequestStatus.PENDING);
	}

	@Test
	void concurrentSubmissionsCreateAtMostOnePendingRequest() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Integer> submit = () -> performConcurrentPost(token, ready, start);

		List<Integer> statuses = runConcurrently(ready, start, submit, submit);

		assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		assertThat(ownerRequestRepository.findAll()).hasSize(1);
	}

	@Test
	void ownerCannotSubmitAnotherOwnerRequest() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);

		mockMvc.perform(post("/api/owner-requests")
				.header("Authorization", bearer(tokenService.createAccessToken(owner)))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNER_REQUEST_NOT_ALLOWED"));
	}

	@Test
	void onlyAdminCanListApproveOrRejectRequests() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String customerToken = tokenService.createAccessToken(customer);
		long requestId = createRequest(customerToken);

		mockMvc.perform(get("/api/admin/owner-requests")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/owner-requests/{id}/approve", requestId)
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/owner-requests/{id}/reject", requestId)
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"Incomplete documents\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void adminApprovalChangesRoleAndFinishedRequestCannotBeProcessedAgain() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		long requestId = createRequest(tokenService.createAccessToken(customer));
		User admin = createUser("admin@example.com", UserRole.ADMIN);
		String adminToken = tokenService.createAccessToken(admin);

		mockMvc.perform(patch("/api/admin/owner-requests/{id}/approve", requestId)
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("APPROVED"))
				.andExpect(jsonPath("$.reviewedBy").value(admin.getId()))
				.andExpect(jsonPath("$.reviewedAt").isNotEmpty());

		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.OWNER);
		assertThat(stadiumRepository.findAllByOwnerIdOrderByCreatedAtDesc(customer.getId()))
				.singleElement()
				.satisfies(stadium -> {
					assertThat(stadium.getName()).isEqualTo("Football Center");
					assertThat(stadium.getStatus()).isEqualTo(StadiumStatus.ACTIVE);
					assertThat(stadium.getSourceOwnerRequestId()).isEqualTo(requestId);
				});

		mockMvc.perform(patch("/api/admin/owner-requests/{id}/approve", requestId)
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNER_REQUEST_NOT_PENDING"));
	}

	@Test
	void rejectionRequiresAReasonAndKeepsCustomerRole() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		long requestId = createRequest(tokenService.createAccessToken(customer));
		User admin = createUser("admin@example.com", UserRole.ADMIN);
		String adminToken = tokenService.createAccessToken(admin);

		mockMvc.perform(patch("/api/admin/owner-requests/{id}/reject", requestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"   \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

		mockMvc.perform(patch("/api/admin/owner-requests/{id}/reject", requestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"  Missing   legal document  \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJECTED"))
				.andExpect(jsonPath("$.rejectionReason").value("Missing legal document"));

		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.CUSTOMER);
	}

	@Test
	void adminCanListAndFilterRequests() throws Exception {
		User first = createUser("first@example.com", UserRole.CUSTOMER);
		User second = createUser("second@example.com", UserRole.CUSTOMER);
		long firstRequestId = createRequest(tokenService.createAccessToken(first));
		createRequest(tokenService.createAccessToken(second));
		User admin = createUser("admin@example.com", UserRole.ADMIN);
		String adminToken = tokenService.createAccessToken(admin);

		mockMvc.perform(patch("/api/admin/owner-requests/{id}/reject", firstRequestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"Missing document\"}"))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/admin/owner-requests")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
		mockMvc.perform(get("/api/admin/owner-requests")
				.param("status", "PENDING")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].status").value("PENDING"));
	}

	@Test
	void twoAdminsCannotProcessTheSameRequestConcurrently() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		long requestId = createRequest(tokenService.createAccessToken(customer));
		User firstAdmin = createUser("admin-one@example.com", UserRole.ADMIN);
		User secondAdmin = createUser("admin-two@example.com", UserRole.ADMIN);
		String firstToken = tokenService.createAccessToken(firstAdmin);
		String secondToken = tokenService.createAccessToken(secondAdmin);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		Callable<Integer> firstApproval = () -> performConcurrentApproval(
				requestId, firstToken, ready, start);
		Callable<Integer> secondApproval = () -> performConcurrentApproval(
				requestId, secondToken, ready, start);
		List<Integer> statuses = runConcurrently(ready, start, firstApproval, secondApproval);

		assertThat(statuses).containsExactlyInAnyOrder(200, 409);
		OwnerRequest stored = ownerRequestRepository.findById(requestId).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo(OwnerRequestStatus.APPROVED);
		assertThat(stored.getReviewedBy().getId()).isIn(firstAdmin.getId(), secondAdmin.getId());
		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.OWNER);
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

	private long createRequest(String token) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/owner-requests")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andExpect(status().isCreated())
				.andReturn();
		JsonNode response = objectMapper.readTree(
				result.getResponse().getContentAsString(StandardCharsets.UTF_8));
		return response.get("id").asLong();
	}

	private int performConcurrentPost(
			String token,
			CountDownLatch ready,
			CountDownLatch start) throws Exception {
		ready.countDown();
		start.await();
		return mockMvc.perform(post("/api/owner-requests")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andReturn()
				.getResponse()
				.getStatus();
	}

	private int performConcurrentApproval(
			long requestId,
			String token,
			CountDownLatch ready,
			CountDownLatch start) throws Exception {
		ready.countDown();
		start.await();
		return mockMvc.perform(patch("/api/admin/owner-requests/{id}/approve", requestId)
				.header("Authorization", bearer(token)))
				.andReturn()
				.getResponse()
				.getStatus();
	}

	private List<Integer> runConcurrently(
			CountDownLatch ready,
			CountDownLatch start,
			Callable<Integer> first,
			Callable<Integer> second) throws Exception {
		List<Future<Integer>> futures = new ArrayList<>();
		futures.add(executor.submit(first));
		futures.add(executor.submit(second));
		ready.await();
		start.countDown();
		List<Integer> statuses = new ArrayList<>();
		for (Future<Integer> future : futures) {
			statuses.add(future.get());
		}
		return statuses;
	}

	private String validRequestJson() {
		return """
				{
				  "businessName":"  Football   Center  ",
				  "contactPhone":"0901 234 567",
				  "representativeName":"Test Owner",
				  "contactEmail":"owner@example.com",
				  "addressLine":"123 Nguyen Hue",
				  "ward":"Ben Nghe",
				  "city":"Ho Chi Minh City",
				  "googleMapsUrl":"https://maps.google.com/?q=football",
				  "verificationDocuments":["https://files.example.com/business-license.pdf"]
				}
				""";
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
