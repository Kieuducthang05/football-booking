package com.footballbooking.stadium;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import jakarta.persistence.EntityManagerFactory;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
class StadiumSearchIntegrationTests extends PostgresIntegrationTest {

	private static final LocalDate MONDAY = LocalDate.of(2026, 8, 3);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private FieldSlotOverrideRepository slotOverrideRepository;

	@Autowired
	private FieldSlotTemplateRepository slotTemplateRepository;

	@Autowired
	private FieldSlotPlanRepository slotPlanRepository;

	@Autowired
	private StadiumOperatingHoursRepository operatingHoursRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		slotOverrideRepository.deleteAllInBatch();
		slotTemplateRepository.deleteAllInBatch();
		slotPlanRepository.deleteAllInBatch();
		jdbcTemplate.update("DELETE FROM field_prices");
		operatingHoursRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void searchRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/stadiums"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
	}

	@Test
	@WithMockUser(username = "customer", roles = "CUSTOMER")
	void searchFiltersByTextLocationFieldTypeFixedSlotPriceAndDate() throws Exception {
		User owner = createOwner();
		Stadium matching = createStadium(
				owner, "Saigon Arena", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field matchingField = createField(matching, "Five-a-side A", FieldType.FIVE_A_SIDE, true);
		createHours(matching, MONDAY.getDayOfWeek(), false);
		createSlotPlan(matchingField, "Matching", true, slot(8, "100000.00", true));

		Stadium wrongType = createStadium(
				owner, "Saigon Eleven", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field elevenAside = createField(wrongType, "Eleven-a-side A", FieldType.ELEVEN_A_SIDE, true);
		createHours(wrongType, MONDAY.getDayOfWeek(), false);
		createSlotPlan(elevenAside, "Wrong type", true, slot(8, "100000.00", true));

		Stadium inactive = createStadium(
				owner, "Saigon Hidden", "District 1", "Ho Chi Minh City", StadiumStatus.INACTIVE);
		Field hiddenField = createField(inactive, "Five-a-side hidden", FieldType.FIVE_A_SIDE, true);
		createHours(inactive, MONDAY.getDayOfWeek(), false);
		createSlotPlan(hiddenField, "Hidden", true, slot(8, "100000.00", true));

		mockMvc.perform(get("/api/stadiums")
				.param("keyword", "saigon")
				.param("city", "Ho Chi Minh City")
				.param("district", "District 1")
				.param("fieldType", "FIVE_A_SIDE")
				.param("minPrice", "90000")
				.param("maxPrice", "120000")
				.param("date", MONDAY.toString())
				.param("page", "0")
				.param("size", "10")
				.param("sort", "name,asc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].id").value(matching.getId()))
				.andExpect(jsonPath("$.content[0].fieldTypes[0]").value("FIVE_A_SIDE"))
				.andExpect(jsonPath("$.content[0].minPrice").value(100000.00));
	}

	@Test
	@WithMockUser(username = "customer", roles = "CUSTOMER")
	void searchAndDetailUseOnlyPublishedBookableFixedSlotPrices() throws Exception {
		User owner = createOwner();

		Stadium fixedStadium = createStadium(
				owner, "Fixed Slot Arena", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field fixedField = createField(fixedStadium, "Fixed Field", FieldType.FIVE_A_SIDE, true);
		createHours(fixedStadium, MONDAY.getDayOfWeek(), false);
		createSlotPlan(
				fixedField,
				"Published",
				true,
				slot(8, "220000.00", true),
				slot(10, "50000.00", false));
		createSlotPlan(fixedField, "Ignored draft", false, slot(12, "1000.00", true));

		Stadium legacyOnlyStadium = createStadium(
				owner, "Legacy Only Arena", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field legacyOnlyField = createField(
				legacyOnlyStadium, "Legacy Field", FieldType.FIVE_A_SIDE, true);
		createHours(legacyOnlyStadium, MONDAY.getDayOfWeek(), false);
		insertLegacyPrice(legacyOnlyField, "120000.00");

		Stadium unbookableStadium = createStadium(
				owner, "Unbookable Arena", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field unbookableField = createField(
				unbookableStadium, "Unbookable Field", FieldType.FIVE_A_SIDE, true);
		createHours(unbookableStadium, MONDAY.getDayOfWeek(), false);
		createSlotPlan(unbookableField, "Only blocked", true, slot(8, "80000.00", false));

		mockMvc.perform(get("/api/stadiums")
				.param("date", MONDAY.toString())
				.param("sort", "minPrice,asc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].id").value(fixedStadium.getId()))
				.andExpect(jsonPath("$.content[0].minPrice").value(220000.00));

		mockMvc.perform(get("/api/stadiums/{id}", fixedStadium.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fields[0].minPrice").value(220000.00))
				.andExpect(jsonPath("$.fields[0].maxPrice").value(220000.00));

		mockMvc.perform(get("/api/stadiums/{id}", legacyOnlyStadium.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fields[0].minPrice").doesNotExist())
				.andExpect(jsonPath("$.fields[0].maxPrice").doesNotExist());
	}

	@Test
	@WithMockUser(username = "customer", roles = "CUSTOMER")
	void searchPaginatesAndSortsWithStableMetadata() throws Exception {
		User owner = createOwner();
		createStadium(owner, "Alpha Stadium", "District 1", "Da Nang", StadiumStatus.ACTIVE);
		createStadium(owner, "Charlie Stadium", "District 3", "Da Nang", StadiumStatus.ACTIVE);
		createStadium(owner, "Bravo Stadium", "District 2", "Da Nang", StadiumStatus.ACTIVE);

		mockMvc.perform(get("/api/stadiums")
				.param("page", "0")
				.param("size", "2")
				.param("sort", "name,desc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.content[0].name").value("Charlie Stadium"))
				.andExpect(jsonPath("$.content[1].name").value("Bravo Stadium"));
	}

	@Test
	void detailReturnsOnlyActiveFieldsAndFixedSlotPriceRange() throws Exception {
		User owner = createOwner();
		Stadium stadium = createStadium(
				owner, "Public Stadium", "District 1", "Hue", StadiumStatus.ACTIVE);
		Field activeField = createField(stadium, "Active Field", FieldType.SEVEN_A_SIDE, true);
		Field inactiveField = createField(stadium, "Inactive Field", FieldType.FIVE_A_SIDE, false);
		createSlotPlan(
				activeField,
				"Published",
				true,
				slot(8, "100000.00", true),
				slot(10, "180000.00", true),
				slot(12, "50000.00", false));
		createSlotPlan(inactiveField, "Inactive field plan", true, slot(8, "1000.00", true));
		createHours(stadium, DayOfWeek.MONDAY, false);
		createHours(stadium, DayOfWeek.SUNDAY, true);

		mockMvc.perform(get("/api/stadiums/{id}", stadium.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fields.length()").value(1))
				.andExpect(jsonPath("$.fields[0].id").value(activeField.getId()))
				.andExpect(jsonPath("$.fields[0].minPrice").value(100000.00))
				.andExpect(jsonPath("$.fields[0].maxPrice").value(180000.00))
				.andExpect(jsonPath("$.minPrice").value(100000.00))
				.andExpect(jsonPath("$.maxPrice").value(180000.00))
				.andExpect(jsonPath("$.operatingHours.length()").value(2));
	}

	@Test
	void publicDetailReturnsNotFoundForMissingOrInactiveStadium() throws Exception {
		User owner = createOwner();
		Stadium inactive = createStadium(
				owner, "Hidden Stadium", "District 1", "Can Tho", StadiumStatus.INACTIVE);

		mockMvc.perform(get("/api/stadiums/{id}", inactive.getId()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
		mockMvc.perform(get("/api/stadiums/{id}/fields", Long.MAX_VALUE))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
	}

	@Test
	@WithMockUser(username = "customer", roles = "CUSTOMER")
	void invalidSearchParametersAreRejected() throws Exception {
		mockMvc.perform(get("/api/stadiums").param("minPrice", "200").param("maxPrice", "100"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		mockMvc.perform(get("/api/stadiums").param("size", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		mockMvc.perform(get("/api/stadiums").param("sort", "ownerId,asc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}

	@Test
	@WithMockUser(username = "customer", roles = "CUSTOMER")
	void searchUsesAConstantNumberOfQueriesForMultipleResults() throws Exception {
		User owner = createOwner();
		for (int index = 0; index < 5; index++) {
			Stadium stadium = createStadium(
					owner, "Stadium " + index, "District 1", "Hanoi", StadiumStatus.ACTIVE);
			Field field = createField(stadium, "Field " + index, FieldType.FIVE_A_SIDE, true);
			createSlotPlan(field, "Plan " + index, true, slot(8, "100000.00", true));
		}

		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();
		mockMvc.perform(get("/api/stadiums").param("size", "100"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(5));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
	}

	private User createOwner() {
		User owner = User.createCustomer(
				"owner@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Owner");
		owner.changeRole(UserRole.OWNER);
		return userRepository.saveAndFlush(owner);
	}

	private Stadium createStadium(
			User owner,
			String name,
			String district,
			String city,
			StadiumStatus status) {
		return stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				name,
				"Public description",
				"123 Main Street",
				"Central Ward",
				district,
				city,
				new BigDecimal("10.776889"),
				new BigDecimal("106.7008060"),
				"+84901234567",
				status));
	}

	private Field createField(Stadium stadium, String name, FieldType type, boolean active) {
		Field field = Field.create(stadium, name, type, "Artificial grass", 14, "Field description");
		if (!active) {
			field.changeStatus(FieldStatus.INACTIVE);
		}
		return fieldRepository.saveAndFlush(field);
	}

	private StadiumOperatingHours createHours(Stadium stadium, DayOfWeek day, boolean closed) {
		return operatingHoursRepository.saveAndFlush(StadiumOperatingHours.create(
				stadium,
				day,
				closed ? null : LocalTime.of(6, 0),
				closed ? null : LocalTime.of(22, 0),
				closed));
	}

	private FieldSlotPlan createSlotPlan(
			Field field,
			String name,
			boolean published,
			SlotDefinition... slots) {
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field,
				name,
				60,
				0,
				LocalTime.of(6, 0),
				LocalTime.of(22, 0),
				LocalDate.of(2026, 1, 1),
				null);
		plan.replaceDays(Set.of(DayOfWeek.values()));
		List<FieldSlotPlan.TemplateDefinition> templates = new ArrayList<>();
		for (int index = 0; index < slots.length; index++) {
			SlotDefinition slot = slots[index];
			templates.add(new FieldSlotPlan.TemplateDefinition(
					LocalTime.of(slot.startHour(), 0),
					new BigDecimal(slot.price()),
					slot.bookable(),
					index));
		}
		plan.replaceTemplates(templates);
		if (published) {
			plan.publish();
		}
		return slotPlanRepository.saveAndFlush(plan);
	}

	private SlotDefinition slot(int startHour, String price, boolean bookable) {
		return new SlotDefinition(startHour, price, bookable);
	}

	private void insertLegacyPrice(Field field, String legacyAmount) {
		jdbcTemplate.update("""
				INSERT INTO field_prices (
				    field_id, day_of_week, start_time, end_time, price_per_hour,
				    effective_from, effective_to, status
				)
				VALUES (?, 'MONDAY', '06:00', '22:00', ?, '2026-01-01', NULL, 'ACTIVE')
				""", field.getId(), new BigDecimal(legacyAmount));
	}

	private record SlotDefinition(int startHour, String price, boolean bookable) {
	}
}
