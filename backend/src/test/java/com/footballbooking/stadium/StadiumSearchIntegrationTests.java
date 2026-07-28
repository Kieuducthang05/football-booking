package com.footballbooking.stadium;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;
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

	private static final LocalDate MONDAY = LocalDate.of(2026, 7, 20);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private FieldPriceRepository fieldPriceRepository;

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

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		fieldPriceRepository.deleteAllInBatch();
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
	void searchFiltersByTextLocationFieldTypePriceAndDate() throws Exception {
		User owner = createOwner();
		Stadium matching = createStadium(
				owner, "Saigon Arena", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field matchingField = createField(matching, "Five-a-side A", FieldType.FIVE_A_SIDE, true);
		createPrice(matchingField, MONDAY.getDayOfWeek(), "100000.00", FieldPriceStatus.ACTIVE);
		createHours(matching, MONDAY.getDayOfWeek(), false);

		Stadium wrongType = createStadium(
				owner, "Saigon Eleven", "District 1", "Ho Chi Minh City", StadiumStatus.ACTIVE);
		Field elevenAside = createField(wrongType, "Eleven-a-side A", FieldType.ELEVEN_A_SIDE, true);
		createPrice(elevenAside, MONDAY.getDayOfWeek(), "100000.00", FieldPriceStatus.ACTIVE);
		createHours(wrongType, MONDAY.getDayOfWeek(), false);

		Stadium inactive = createStadium(
				owner, "Saigon Hidden", "District 1", "Ho Chi Minh City", StadiumStatus.INACTIVE);
		Field hiddenField = createField(inactive, "Five-a-side hidden", FieldType.FIVE_A_SIDE, true);
		createPrice(hiddenField, MONDAY.getDayOfWeek(), "100000.00", FieldPriceStatus.ACTIVE);
		createHours(inactive, MONDAY.getDayOfWeek(), false);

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
				.andExpect(jsonPath("$.totalPages").value(1))
				.andExpect(jsonPath("$.content[0].id").value(matching.getId()))
				.andExpect(jsonPath("$.content[0].fieldTypes[0]").value("FIVE_A_SIDE"))
				.andExpect(jsonPath("$.content[0].minPrice").value(100000.00))
				.andExpect(jsonPath("$.content[0].ownerId").doesNotExist())
				.andExpect(jsonPath("$.content[0].status").doesNotExist())
				.andExpect(jsonPath("$.content[0].createdAt").doesNotExist());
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
				.andExpect(jsonPath("$.first").value(true))
				.andExpect(jsonPath("$.last").value(false))
				.andExpect(jsonPath("$.content[0].name").value("Charlie Stadium"))
				.andExpect(jsonPath("$.content[1].name").value("Bravo Stadium"));
	}

	@Test
	void detailAndFieldsReturnOnlyActiveDataAndReferencePrices() throws Exception {
		User owner = createOwner();
		Stadium stadium = createStadium(
				owner, "Public Stadium", "District 1", "Hue", StadiumStatus.ACTIVE);
		Field activeField = createField(stadium, "Active Field", FieldType.SEVEN_A_SIDE, true);
		Field inactiveField = createField(stadium, "Inactive Field", FieldType.FIVE_A_SIDE, false);
		createPrice(activeField, DayOfWeek.MONDAY, "100000.00", FieldPriceStatus.ACTIVE);
		createPrice(activeField, DayOfWeek.TUESDAY, "180000.00", FieldPriceStatus.ACTIVE);
		createPrice(activeField, DayOfWeek.WEDNESDAY, "50000.00", FieldPriceStatus.INACTIVE);
		createPrice(inactiveField, DayOfWeek.MONDAY, "1000.00", FieldPriceStatus.ACTIVE);
		createHours(stadium, DayOfWeek.MONDAY, false);
		createHours(stadium, DayOfWeek.SUNDAY, true);

		mockMvc.perform(get("/api/stadiums/{id}", stadium.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(stadium.getId()))
				.andExpect(jsonPath("$.fields.length()").value(1))
				.andExpect(jsonPath("$.fields[0].id").value(activeField.getId()))
				.andExpect(jsonPath("$.fields[0].minPrice").value(100000.00))
				.andExpect(jsonPath("$.fields[0].maxPrice").value(180000.00))
				.andExpect(jsonPath("$.minPrice").value(100000.00))
				.andExpect(jsonPath("$.maxPrice").value(180000.00))
				.andExpect(jsonPath("$.operatingHours.length()").value(2))
				.andExpect(jsonPath("$.imageUrls.length()").value(0))
				.andExpect(jsonPath("$.averageRating").isEmpty())
				.andExpect(jsonPath("$.owner.id").value(owner.getId()))
				.andExpect(jsonPath("$.owner.fullName").value(owner.getFullName()))
				.andExpect(jsonPath("$.owner.email").doesNotExist())
				.andExpect(jsonPath("$.owner.phone").doesNotExist())
				.andExpect(jsonPath("$.ownerId").doesNotExist())
				.andExpect(jsonPath("$.status").doesNotExist());

		mockMvc.perform(get("/api/stadiums/{id}/fields", stadium.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(activeField.getId()))
				.andExpect(jsonPath("$[0].status").doesNotExist());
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
			createPrice(field, DayOfWeek.MONDAY, "100000.00", FieldPriceStatus.ACTIVE);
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

	private FieldPrice createPrice(
			Field field,
			DayOfWeek day,
			String amount,
			FieldPriceStatus status) {
		return fieldPriceRepository.saveAndFlush(FieldPrice.create(
				field,
				day,
				LocalTime.of(6, 0),
				LocalTime.of(22, 0),
				new BigDecimal(amount),
				LocalDate.of(2026, 1, 1),
				null,
				status));
	}

	private StadiumOperatingHours createHours(Stadium stadium, DayOfWeek day, boolean closed) {
		return operatingHoursRepository.saveAndFlush(StadiumOperatingHours.create(
				stadium,
				day,
				closed ? null : LocalTime.of(6, 0),
				closed ? null : LocalTime.of(22, 0),
				closed));
	}
}
