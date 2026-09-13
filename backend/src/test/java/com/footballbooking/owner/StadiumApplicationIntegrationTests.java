package com.footballbooking.owner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.owner.domain.StadiumApplication;
import com.footballbooking.owner.domain.StadiumApplicationStatus;
import com.footballbooking.owner.infrastructure.StadiumApplicationRepository;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class StadiumApplicationIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private StadiumApplicationRepository applicationRepository;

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
	private PlatformTransactionManager transactionManager;

	private ExecutorService executor;

	@BeforeEach
	void cleanDatabase() {
		stadiumRepository.deleteAllInBatch();
		applicationRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		executor = Executors.newFixedThreadPool(2);
	}

	@AfterEach
	void cleanUp() {
		executor.shutdownNow();
		stadiumRepository.deleteAllInBatch();
		applicationRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void customerCanSubmitAndReadANormalizedRequest() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);

		mockMvc.perform(post("/api/stadium-applications")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.userId").value(customer.getId()))
				.andExpect(jsonPath("$.applicantRole").value("CUSTOMER"))
				.andExpect(jsonPath("$.businessName").value("Football Center"))
				.andExpect(jsonPath("$.contactPhone").value("+84901234567"))
				.andExpect(jsonPath("$.verificationDocuments[0]")
						.value("https://files.example.com/business-license.pdf"))
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.reviewedBy").doesNotExist());

		mockMvc.perform(get("/api/stadium-applications/me")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING"));
	}

	@Test
	void stadiumApplicationDoesNotRequireDistrict() throws Exception {
		User customer = createUser("extended-customer@example.com", UserRole.CUSTOMER);
		String token = tokenService.createAccessToken(customer);

		mockMvc.perform(post("/api/stadium-applications")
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

		StadiumApplication saved = applicationRepository.findAll().getFirst();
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
				{"businessName":"Football Center","contactPhone":"0901234567","verificationDocuments":[],"evidences":[null]}
				""",
				"""
				{"businessName":"Football Center","contactPhone":"bad-phone","verificationDocuments":["https://files.example.com/license.pdf"]}
				""",
				"""
				{"businessName":"Football Center","contactPhone":"0901234567","verificationDocuments":["http://files.example.com/license.pdf"]}
				""");

		for (String payload : payloads) {
			mockMvc.perform(post("/api/stadium-applications")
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

		mockMvc.perform(post("/api/stadium-applications")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validRequestJson()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STADIUM_APPLICATION_PENDING_EXISTS"));

		mockMvc.perform(patch("/api/stadium-applications/me/cancel")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.CUSTOMER);
		assertThat(stadiumRepository.findAll()).isEmpty();

		createRequest(token);
		assertThat(applicationRepository.findAll())
				.extracting(StadiumApplication::getStatus)
				.containsExactlyInAnyOrder(StadiumApplicationStatus.CANCELLED, StadiumApplicationStatus.PENDING);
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
		assertThat(applicationRepository.findAll()).hasSize(1);
	}

	@Test
	void ownerCanSubmitAnAdditionalStadiumApplicationAndKeepsOwnerRoleOnApproval() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		long applicationId = createRequest(tokenService.createAccessToken(owner));
		User admin = createUser("admin-owner-application@example.com", UserRole.ADMIN);

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/approve", applicationId)
				.header("Authorization", bearer(tokenService.createAccessToken(admin))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("APPROVED"))
				.andExpect(jsonPath("$.applicantRole").value("OWNER"));

		assertThat(userRepository.findById(owner.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.OWNER);
		assertThat(stadiumRepository.findAllByOwnerIdOrderByCreatedAtDesc(owner.getId()))
				.singleElement()
				.satisfies(stadium -> {
					assertThat(stadium.getStatus()).isEqualTo(StadiumStatus.ACTIVE);
					assertThat(stadium.getSourceApplicationId()).isEqualTo(applicationId);
				});
	}

	@Test
	void ownerStaffAndAdminCannotSubmitStadiumApplications() throws Exception {
		for (UserRole role : List.of(UserRole.OWNER_STAFF, UserRole.ADMIN)) {
			User user = createUser(role.name().toLowerCase() + "@example.com", role);
			mockMvc.perform(post("/api/stadium-applications")
					.header("Authorization", bearer(tokenService.createAccessToken(user)))
					.contentType(MediaType.APPLICATION_JSON)
					.content(validRequestJson()))
					.andExpect(status().isForbidden());
		}
		assertThat(applicationRepository.findAll()).isEmpty();
	}

	@Test
	void approvalRejectsAnApplicantWhoseCurrentRoleIsNoLongerEligible() throws Exception {
		User customer = createUser("role-changed-applicant@example.com", UserRole.CUSTOMER);
		long applicationId = createRequest(tokenService.createAccessToken(customer));
		customer.changeRole(UserRole.OWNER_STAFF);
		userRepository.saveAndFlush(customer);
		User admin = createUser("role-validation-admin@example.com", UserRole.ADMIN);

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/approve", applicationId)
				.header("Authorization", bearer(tokenService.createAccessToken(admin))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STADIUM_APPLICATION_APPLICANT_ROLE_INVALID"));

		assertThat(applicationRepository.findById(applicationId).orElseThrow().getStatus())
				.isEqualTo(StadiumApplicationStatus.PENDING);
		assertThat(stadiumRepository.findAll()).isEmpty();
	}

	@Test
	void onlyAdminCanListApproveOrRejectRequests() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		String customerToken = tokenService.createAccessToken(customer);
		long requestId = createRequest(customerToken);

		mockMvc.perform(get("/api/admin/stadium-applications")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/approve", requestId)
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/reject", requestId)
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

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/approve", requestId)
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("APPROVED"))
				.andExpect(jsonPath("$.reviewedBy").value(admin.getId()))
				.andExpect(jsonPath("$.reviewedAt").isNotEmpty());

		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.OWNER);
		new TransactionTemplate(transactionManager).executeWithoutResult(ignored ->
				assertThat(stadiumRepository.findAllByOwnerIdOrderByCreatedAtDesc(customer.getId()))
						.singleElement()
						.satisfies(stadium -> {
							assertThat(stadium.getName()).isEqualTo("Football Center");
							assertThat(stadium.getStatus()).isEqualTo(StadiumStatus.ACTIVE);
							assertThat(stadium.getSourceApplicationId()).isEqualTo(requestId);
							assertThat(stadium.getEvidences()).hasSize(1);
						}));

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/approve", requestId)
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STADIUM_APPLICATION_NOT_PENDING"));
	}

	@Test
	void rejectionRequiresAReasonAndKeepsCustomerRole() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		long requestId = createRequest(tokenService.createAccessToken(customer));
		User admin = createUser("admin@example.com", UserRole.ADMIN);
		String adminToken = tokenService.createAccessToken(admin);

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/reject", requestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"   \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/reject", requestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"  Missing   legal document  \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJECTED"))
				.andExpect(jsonPath("$.rejectionReason").value("Missing legal document"));

		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.CUSTOMER);
		assertThat(stadiumRepository.findAll()).isEmpty();
	}

	@Test
	void rejectingAnOwnersAdditionalLocationKeepsOwnerRoleAndCreatesNoStadium() throws Exception {
		User owner = createUser("rejected-owner@example.com", UserRole.OWNER);
		long applicationId = createRequest(tokenService.createAccessToken(owner));
		User admin = createUser("owner-rejection-admin@example.com", UserRole.ADMIN);

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/reject", applicationId)
				.header("Authorization", bearer(tokenService.createAccessToken(admin)))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"Location evidence is incomplete\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJECTED"));

		assertThat(userRepository.findById(owner.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.OWNER);
		assertThat(stadiumRepository.findAll()).isEmpty();
	}

	@Test
	void adminCanListAndFilterRequests() throws Exception {
		User first = createUser("first@example.com", UserRole.CUSTOMER);
		User second = createUser("second@example.com", UserRole.CUSTOMER);
		User owner = createUser("additional-location-owner@example.com", UserRole.OWNER);
		long firstRequestId = createRequest(tokenService.createAccessToken(first));
		createRequest(tokenService.createAccessToken(second));
		createRequest(tokenService.createAccessToken(owner));
		User admin = createUser("admin@example.com", UserRole.ADMIN);
		String adminToken = tokenService.createAccessToken(admin);

		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/reject", firstRequestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"Missing document\"}"))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/admin/stadium-applications")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[*].applicantRole")
						.value(containsInAnyOrder("CUSTOMER", "CUSTOMER", "OWNER")));
		mockMvc.perform(get("/api/admin/stadium-applications")
				.param("status", "PENDING")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[*].status")
						.value(containsInAnyOrder("PENDING", "PENDING")))
				.andExpect(jsonPath("$[*].applicantRole")
						.value(containsInAnyOrder("CUSTOMER", "OWNER")));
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
		StadiumApplication stored = applicationRepository.findById(requestId).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo(StadiumApplicationStatus.APPROVED);
		assertThat(stored.getReviewedBy().getId()).isIn(firstAdmin.getId(), secondAdmin.getId());
		assertThat(userRepository.findById(customer.getId()).orElseThrow().getRole())
				.isEqualTo(UserRole.OWNER);
		assertThat(stadiumRepository.findAll()).hasSize(1);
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
		MvcResult result = mockMvc.perform(post("/api/stadium-applications")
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
		return mockMvc.perform(post("/api/stadium-applications")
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
		return mockMvc.perform(patch("/api/admin/stadium-applications/{id}/approve", requestId)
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
