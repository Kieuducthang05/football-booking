package com.footballbooking.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class FieldSlotPlanIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private FieldSlotOverrideRepository overrideRepository;

	@Autowired
	private FieldSlotPlanRepository planRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private StadiumOperatingHoursRepository operatingHoursRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		overrideRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		planRepository.deleteAllInBatch();
		operatingHoursRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void ownerPreviewsCreatesPublishesAndManagesSlotPlan() throws Exception {
		Fixture fixture = createFixture();
		String token = tokenService.createAccessToken(fixture.owner());
		configureHours(fixture.stadium());

		mockMvc.perform(post("/api/owner/fields/{fieldId}/slot-plans/preview", fixture.field().getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "windowStartTime":"06:00",
						  "windowEndTime":"11:00",
						  "durationMinutes":90,
						  "breakMinutes":0,
						  "defaultPrice":350000
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.slots.length()").value(3))
				.andExpect(jsonPath("$.remainingMinutes").value(30));

		JsonNode draft = createPlan(token, fixture.field().getId(), "Lịch ngày thường", "[\"MONDAY\"]");
		long planId = draft.get("id").asLong();
		assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
		assertThat(draft.get("slots").size()).isEqualTo(2);

		mockMvc.perform(get("/api/owner/fields/{fieldId}/slot-plans", fixture.field().getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].name").value("Lịch ngày thường"));

		JsonNode published = objectMapper.readTree(mockMvc.perform(
				post("/api/owner/fields/{fieldId}/slot-plans/{planId}/publish",
						fixture.field().getId(),
						planId)
						.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLISHED"))
				.andReturn().getResponse().getContentAsString());

		mockMvc.perform(patch(
				"/api/owner/fields/{fieldId}/slot-plans/{planId}/slots/prices",
				fixture.field().getId(),
				planId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"slotIds":[],"priceAmount":500000,"version":%d}
						""".formatted(published.get("version").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.slots[0].priceAmount").value(500000))
				.andExpect(jsonPath("$.slots[1].priceAmount").value(500000));

		mockMvc.perform(patch(
				"/api/owner/fields/{fieldId}/slot-plans/{planId}/status",
				fixture.field().getId(),
				planId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status":"INACTIVE","version":%d}
						""".formatted(published.get("version").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INACTIVE"));
	}

	@Test
	void ownershipRoleDraftDeleteCopyVersionAndOverrideRulesAreEnforced() throws Exception {
		Fixture fixture = createFixture();
		User otherOwner = createUser("other-owner@example.com", UserRole.OWNER);
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		Stadium otherStadium = createStadium(otherOwner, "Other Stadium");
		Field otherField = createField(otherStadium, "Other Field");
		String token = tokenService.createAccessToken(fixture.owner());
		configureHours(fixture.stadium());

		JsonNode draft = createPlan(token, fixture.field().getId(), "Bản nháp", "[\"SATURDAY\",\"SUNDAY\"]");
		long planId = draft.get("id").asLong();

		mockMvc.perform(get("/api/owner/fields/{fieldId}/slot-plans", fixture.field().getId())
				.header("Authorization", bearer(tokenService.createAccessToken(otherOwner))))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/owner/fields/{fieldId}/slot-plans", fixture.field().getId())
				.header("Authorization", bearer(tokenService.createAccessToken(customer))))
				.andExpect(status().isForbidden());

		mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-plans/{planId}/copy",
				fixture.field().getId(),
				planId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "targetFieldId":%d,
						  "name":"Sao chép sai chủ",
						  "effectiveFrom":"2030-01-01"
						}
						""".formatted(otherField.getId())))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete(
				"/api/owner/fields/{fieldId}/slot-plans/{planId}",
				fixture.field().getId(),
				planId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());
		assertThat(planRepository.findById(planId)).isEmpty();

		JsonNode publishable = createPlan(
				token,
				fixture.field().getId(),
				"Lịch có phiên bản",
				"[\"MONDAY\"]");
		long publishedPlanId = publishable.get("id").asLong();
		JsonNode published = objectMapper.readTree(mockMvc.perform(
				post("/api/owner/fields/{fieldId}/slot-plans/{planId}/publish",
						fixture.field().getId(),
						publishedPlanId)
						.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString());
		long slotId = published.get("slots").get(0).get("id").asLong();

		mockMvc.perform(post("/api/owner/fields/{fieldId}/slot-overrides", fixture.field().getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "specificDate":"2030-01-07",
						  "scope":"SLOT",
						  "slotTemplateId":%d,
						  "availabilityStatus":"MAINTENANCE",
						  "overridePrice":450000,
						  "reason":"Bảo trì cỏ"
						}
						""".formatted(slotId)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.availabilityStatus").value("MAINTENANCE"))
				.andExpect(jsonPath("$.overridePrice").value(450000));

		mockMvc.perform(get("/api/owner/fields/{fieldId}/slot-overrides", fixture.field().getId())
				.header("Authorization", bearer(token))
				.param("from", "2030-01-01")
				.param("to", "2030-01-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-plans/{planId}/versions",
				fixture.field().getId(),
				publishedPlanId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name":"Phiên bản tháng 2","effectiveFrom":"2030-02-01"}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.sourcePlanId").value(publishedPlanId))
				.andExpect(jsonPath("$.slots.length()").value(2));
	}

	private JsonNode createPlan(
			String token,
			Long fieldId,
			String name,
			String daysJson) throws Exception {
		String payload = """
				{
				  "name":"%s",
				  "durationMinutes":90,
				  "breakMinutes":0,
				  "windowStartTime":"06:00",
				  "windowEndTime":"12:00",
				  "effectiveFrom":"2030-01-01",
				  "effectiveTo":null,
				  "days":%s,
				  "slots":[
				    {"startTime":"06:00","priceAmount":300000,"bookable":true,"displayOrder":0},
				    {"startTime":"07:30","priceAmount":350000,"bookable":true,"displayOrder":1}
				  ]
				}
				""".formatted(name, daysJson);
		return objectMapper.readTree(mockMvc.perform(
				post("/api/owner/fields/{fieldId}/slot-plans", fieldId)
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(payload))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString());
	}

	private Fixture createFixture() {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Owned Stadium");
		return new Fixture(owner, stadium, createField(stadium, "Field A"));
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

	private Stadium createStadium(User owner, String name) {
		return stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				name,
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				new BigDecimal("10.776889"),
				new BigDecimal("106.7008060"),
				"+84901234567",
				StadiumStatus.ACTIVE));
	}

	private Field createField(Stadium stadium, String name) {
		return fieldRepository.saveAndFlush(Field.create(
				stadium,
				name,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				10,
				null));
	}

	private void configureHours(Stadium stadium) {
		for (DayOfWeek day : DayOfWeek.values()) {
			operatingHoursRepository.save(StadiumOperatingHours.create(
					stadium,
					day,
					LocalTime.of(5, 0),
					LocalTime.of(23, 0),
					false));
		}
		operatingHoursRepository.flush();
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record Fixture(User owner, Stadium stadium, Field field) {
	}
}
