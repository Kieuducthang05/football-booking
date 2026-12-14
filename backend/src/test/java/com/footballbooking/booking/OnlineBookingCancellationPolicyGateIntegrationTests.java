package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlan.TemplateDefinition;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class OnlineBookingCancellationPolicyGateIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository historyRepository;

	@Autowired
	private FieldSlotPlanRepository planRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@BeforeEach
	void setUp() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@AfterEach
	void tearDown() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void productionCreateFailsClosedWhenNoAuthoritativeCancellationPolicyExists()
			throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = LocalDate.now(ZoneOffset.UTC)
				.plusWeeks(1)
				.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
		long slotId = createPublishedPlan(fixture.field(), date).getTemplates().getFirst().getId();

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", "Bearer " + tokenService.createAccessToken(fixture.customer()))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "fieldId":%d,
						  "bookingDate":"%s",
						  "slotTemplateId":%d,
						  "contactName":"Policy Gate Customer",
						  "contactPhone":"+84901234567"
						}
						""".formatted(fixture.field().getId(), date, slotId)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CANCELLATION_POLICY_REQUIRED"));

		assertThat(bookingRepository.count()).isZero();
		assertThat(historyRepository.findAll()).isEmpty();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT count(*) FROM field_slot_occupancies",
				Long.class)).isZero();
	}


    private static final String VALID = """
            {"tiers":[{"cutoffMinutes":1440,"refundPercentage":100},{"cutoffMinutes":0,"refundPercentage":0}]}
            """;

    private String policyUrl(Fixture f) { return "/api/owner/stadiums/" + f.field().getStadium().getId() + "/cancellation-policy"; }
    private String token(User u) { return "Bearer " + tokenService.createAccessToken(u); }

    @Test
    void ownerCreatesImmutableVersionsAndCannotReadOrWriteForeignStadium() throws Exception {
        var f = createFixture(); var foreign = createFixture();
        mockMvc.perform(get(policyUrl(f)).header("Authorization", token(f.owner())))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANCELLATION_POLICY_REQUIRED"));
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.tiers[0].cutoffMinutes").value(0));
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        mockMvc.perform(get(policyUrl(f)).header("Authorization", token(foreign.owner())))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(foreign.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isNotFound());
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.customer()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isForbidden());
        mockMvc.perform(put(policyUrl(f)).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isUnauthorized());
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM stadium_cancellation_policies", Long.class)).isEqualTo(2);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE stadium_cancellation_policies SET version = 7"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM stadium_cancellation_policies"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO stadium_cancellation_policies(stadium_id, version, created_by, created_at, tiers)
                VALUES (?, 3, ?, now(), '[{"cutoffMinutes":0,"refundPercentage":0}]'::jsonb)
                """, f.field().getStadium().getId(), foreign.owner().getId()))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
        "{\"tiers\":[]}",
        "{\"tiers\":[{\"cutoffMinutes\":60,\"refundPercentage\":50}]}",
        "{\"tiers\":[{\"cutoffMinutes\":0,\"refundPercentage\":0},{\"cutoffMinutes\":0,\"refundPercentage\":100}]}",
        "{\"tiers\":[{\"cutoffMinutes\":0,\"refundPercentage\":50},{\"cutoffMinutes\":60,\"refundPercentage\":25}]}",
        "{\"tiers\":[{\"cutoffMinutes\":-1,\"refundPercentage\":0}]}",
        "{\"tiers\":[{\"cutoffMinutes\":0,\"refundPercentage\":101}]}",
        "{\"tiers\":[{\"cutoffMinutes\":0,\"refundPercentage\":0.001}]}",
        "{\"tiers\":[null]}"
    })
    void invalidPoliciesAreRejectedWithoutPersistingVersion(String json) throws Exception {
        var f = createFixture();
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM stadium_cancellation_policies", Long.class)).isZero();
    }

    @Test
    void onlineAndOfflineSnapshotsRemainAtCreationVersionAfterPolicyUpdateAndReplay() throws Exception {
        var f = createFixture(); var date = LocalDate.now(ZoneOffset.UTC).plusWeeks(2);
        long slot = createPublishedPlan(f.field(), date).getTemplates().getFirst().getId();
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isOk());
        String key = UUID.randomUUID().toString();
        String payload = """
                {"fieldId":%d,"bookingDate":"%s","slotTemplateId":%d,"contactName":"Snapshot customer","contactPhone":"+84901234567","cancellationPolicyId":999999,"cancellationPolicyVersion":999,"cancellationPolicySnapshotProvenance":"NATIVE"}
                """.formatted(f.field().getId(), date, slot);
        mockMvc.perform(post("/api/bookings").header("Authorization", token(f.customer()))
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(1));
        String offline = """
                {"customerId":%d,"fieldId":%d,"bookingDate":"%s","slotTemplateId":%d,"contactName":"Offline","contactPhone":"+84901234567"}
                """.formatted(f.customer().getId(), f.field().getId(), date.plusDays(7), slot);
        mockMvc.perform(post("/api/owner/bookings").header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(offline))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancellationPolicySnapshotProvenance").value("NATIVE"))
                .andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(1));
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID.replace("100", "75"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/bookings").header("Authorization", token(f.customer()))
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(1))
                .andExpect(jsonPath("$.cancellationPolicySnapshot.tiers[1].refundPercentage").value(100));
        for (var b : bookingRepository.findAll()) {
            mockMvc.perform(get("/api/bookings/" + b.getId()).header("Authorization", token(f.customer())))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(1));
        }
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM booking_cancellation_policy_snapshot_tiers", Long.class)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM bookings WHERE cancellation_policy_id = 999999", Long.class)).isZero();
        mockMvc.perform(post("/api/bookings").header("Authorization", token(f.customer()))
                .header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content(payload.replace(date.toString(), date.plusDays(14).toString())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(2))
                .andExpect(jsonPath("$.cancellationPolicySnapshot.tiers[1].refundPercentage").value(75));
    }

    @Test
    void offlineWithoutPolicyFailsClosedWithNoBookingOrPayment() throws Exception {
        var f = createFixture(); var date = LocalDate.now(ZoneOffset.UTC).plusWeeks(2);
        long slot = createPublishedPlan(f.field(), date).getTemplates().getFirst().getId();
        mockMvc.perform(post("/api/owner/bookings").header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"customerId":%d,"fieldId":%d,"bookingDate":"%s","slotTemplateId":%d,"contactName":"Offline","contactPhone":"+84901234567"}
                """.formatted(f.customer().getId(), f.field().getId(), date, slot)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANCELLATION_POLICY_REQUIRED"));
        assertThat(bookingRepository.count()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM payments", Long.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM field_slot_occupancies", Long.class)).isZero();
    }


    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "bookings,false", "field_slot_occupancies,false", "booking_status_history,false", "notifications,false",
        "bookings,true", "field_slot_occupancies,true", "booking_status_history,true", "notifications,true"
    })
    void injectedCreateReserveHistoryNotificationFailuresRollbackEntireGraph(String table, boolean offline) throws Exception {
        var f = createFixture(); var date = LocalDate.now(ZoneOffset.UTC).plusWeeks(2);
        long slot = createPublishedPlan(f.field(), date).getTemplates().getFirst().getId();
        mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                .contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isOk());
        String key = UUID.randomUUID().toString();
        String payload = """
                {"customerId":%d,"fieldId":%d,"bookingDate":"%s","slotTemplateId":%d,"contactName":"Rollback","contactPhone":"+84901234567"}
                """.formatted(f.customer().getId(), f.field().getId(), date, slot);
        String route = offline ? "/api/owner/bookings" : "/api/bookings";
        String auth = token(offline ? f.owner() : f.customer());
        jdbcTemplate.execute("CREATE FUNCTION bd01_fail_insert() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'BD01 injected failure'; END $$");
        try {
            jdbcTemplate.execute("CREATE TRIGGER bd01_fail_insert BEFORE INSERT ON " + table + " FOR EACH ROW EXECUTE FUNCTION bd01_fail_insert()");
            mockMvc.perform(post(route).header("Authorization", auth).header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isInternalServerError());
            for (String graphTable : List.of("bookings", "payments", "field_slot_occupancies", "booking_status_history", "notifications", "booking_cancellation_policy_snapshot_tiers")) {
                assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM " + graphTable, Long.class)).as(graphTable).isZero();
            }
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS bd01_fail_insert ON " + table);
            jdbcTemplate.execute("DROP FUNCTION bd01_fail_insert()");
        }
        mockMvc.perform(post(route).header("Authorization", auth).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isCreated());
    }

    @Test
    void concurrentOwnerUpdatesSerializeIntoDistinctVersions() throws Exception {
        var f = createFixture(); var barrier = new java.util.concurrent.CyclicBarrier(2);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> update = () -> {
                barrier.await(10, java.util.concurrent.TimeUnit.SECONDS);
                return mockMvc.perform(put(policyUrl(f)).header("Authorization", token(f.owner()))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID)).andReturn().getResponse().getStatus();
            };
            var a = pool.submit(update); var b = pool.submit(update);
            assertThat(a.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(b.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(200);
        }
        assertThat(jdbcTemplate.queryForList("SELECT version FROM stadium_cancellation_policies ORDER BY version", Long.class))
                .containsExactly(1L, 2L);
    }


    @Test
    void seedRefusesOrdinaryTestDatabaseEvenWithExplicitIds() throws Exception {
        String seed = "SELECT set_config('app.seed.stadium_id','1',false), set_config('app.seed.owner_id','1',false); "
                + java.nio.file.Files.readString(java.nio.file.Path.of("../scripts/demo/seed-cancellation-policy.sql"));
        assertThatThrownBy(() -> jdbcTemplate.execute(seed)).isInstanceOf(org.springframework.dao.DataAccessException.class)
                .hasMessageContaining("dedicated football_booking_demo_");
    }


    @Test
    void runtimeOpenApiExposesBothOwnerPolicyOperations() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/owner/stadiums/{id}/cancellation-policy'].get").exists())
                .andExpect(jsonPath("$.paths['/api/owner/stadiums/{id}/cancellation-policy'].put.requestBody").exists());
    }

	private FieldSlotPlan createPublishedPlan(Field field, LocalDate date) {
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field, "Policy gate plan", 90, 0,
				LocalTime.of(6, 0), LocalTime.of(12, 0),
				date.minusDays(1), date.plusDays(30));
		plan.replaceDays(Set.of(date.getDayOfWeek()));
		plan.replaceTemplates(List.of(
				new TemplateDefinition(LocalTime.of(6, 0), new BigDecimal("300000"), true, 0)));
		plan.publish();
		return planRepository.saveAndFlush(plan);
	}

	private Fixture createFixture() {
		String unique = Long.toUnsignedString(System.nanoTime());
		User owner = userRepository.saveAndFlush(User.createCustomer(
				"policy-owner-" + unique + "@example.com", null,
				passwordEncoder.encode("StrongPass123"), "Policy Owner"));
		owner.changeRole(com.footballbooking.user.domain.UserRole.OWNER);
		owner = userRepository.saveAndFlush(owner);
		User customer = userRepository.saveAndFlush(User.createCustomer(
				"policy-customer-" + unique + "@example.com", null,
				passwordEncoder.encode("StrongPass123"), "Policy Customer"));
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner, "Policy Stadium " + unique, null,
				"123 Nguyen Hue", "Ben Nghe", "District 1", "Ho Chi Minh City",
				"+84901234567", StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium, "Policy Field " + unique, FieldType.FIVE_A_SIDE, null, null));
		return new Fixture(owner, customer, field);
	}

	private record Fixture(User owner, User customer, Field field) {
	}
}
