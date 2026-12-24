package com.footballbooking.booking;

import static com.footballbooking.booking.V39FixtureTransfer.*;
import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.footballbooking.FootballBookingApiApplication;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.postgresql.PostgreSQLContainer;

class V39UpgradeTests {
    private static final String MAIN = "classpath:db/migration";
    private static final String PASSWORD = "Only-for-this-fixture-309!";

    private static Flyway migrations(PostgreSQLContainer db, String target, String... locations) {
        return Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations(locations).target(target).load();
    }

    private static Connection connect(PostgreSQLContainer db, boolean readOnly) throws SQLException {
        var c = DriverManager.getConnection(db.getJdbcUrl(), db.getUsername(), db.getPassword());
        c.setReadOnly(readOnly);
        c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        c.setAutoCommit(false);
        return c;
    }

    private static Seal fixture(PostgreSQLContainer db, boolean with40) throws Exception {
        var legacy = migrations(db, "39", MAIN, "classpath:legacy-s207");
        legacy.migrate();
        legacy.validate();
        try (var c = connect(db, false); var s = c.createStatement()) {
            var before = seal(c);
            s.execute(Files.readString(Path.of("src/test/resources/bd09/v39.sql")));
            try (var user = c.prepareStatement("UPDATE users SET password_hash=? WHERE id=2")) {
                user.setString(1, new BCryptPasswordEncoder().encode(PASSWORD));
                assertThat(user.executeUpdate()).isOne();
            }
            c.commit();
            if (!with40) return before;
        }
        var policy = migrations(db, "40", MAIN, "classpath:legacy-s207");
        assertThat(policy.migrate().migrationsExecuted).isOne();
        policy.validate();
        try (var c = connect(db, false); var s = c.createStatement()) {
            var before = seal(c);
            s.execute("""
                    INSERT INTO stadium_cancellation_policies(stadium_id,version,created_by,created_at,tiers)
                    VALUES(1,1,1,now(),'[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":60,"refundPercentage":80}]')
                    """);
            c.commit();
            return before;
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void upgradeToCanonical47AndReadBack(boolean with40) throws Exception {
        String pair = UUID.randomUUID().toString().replace("-", "");
        String lineage = with40 ? "v39_v40" : "v39";
        try (var src = new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("bd09_" + lineage + "_" + pair);
             var dst = new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("bd09_v42_" + pair)) {
            src.start();
            var origin = fixture(src, with40);
            dst.start();
            var canonical = migrations(dst, "42", MAIN);
            canonical.migrate();
            canonical.validate();
            Snapshot data;
            Seal clean;
            try (var source = connect(src, true); var target = connect(dst, false)) {
                assertThat(scalar(source, "SHOW transaction_read_only")).isEqualTo("on");
                assertThat(versions(source)).isEqualTo(with40 ? "38,39,40" : "38,39");
                assertThat(versions(target)).isEqualTo("38,40,42");
                data = snapshot(source);
                clean = seal(target);
                assertThat(data.rows()).hasSize(with40 ? 19 : 18);
                var drift = new Seal(origin.database(), "wrong shape", origin.history());
                assertThatThrownBy(() -> transfer(source, target, drift, clean, data, false))
                        .hasMessageContaining("Checkpoint mismatch");
                var mismatch = new Seal(origin.database(), origin.shape(), "wrong history");
                assertThatThrownBy(() -> transfer(source, target, mismatch, clean, data, false))
                        .hasMessageContaining("Checkpoint mismatch");
                var wrongData = new Snapshot(java.util.Map.of(), data.sequences());
                assertThatThrownBy(() -> transfer(source, target, origin, clean, wrongData, false))
                        .hasMessageContaining("Checkpoint mismatch");
                var pristine = snapshot(target);
                assertThatThrownBy(() -> transfer(source, target, origin, clean, data, true))
                        .isInstanceOf(SQLException.class).hasMessageContaining("Injected failure after FK checks");
                assertThat(snapshot(target)).isEqualTo(pristine);
                assertThat(seal(target)).isEqualTo(clean);
                transfer(source, target, origin, clean, data, false);
                assertThatThrownBy(() -> transfer(source, target, origin, clean, data, false))
                        .hasMessageContaining("Dirty target");
                assertThat(snapshot(target)).isEqualTo(data);
            }
            var shipped = migrations(dst, "latest", MAIN);
            assertThat(shipped.migrate().migrationsExecuted).isEqualTo(5);
            shipped.validate();
            assertThat(shipped.migrate().migrationsExecuted).isZero();
            try (var target = connect(dst, true)) {
                assertThat(versions(target)).isEqualTo("38,40,42,43,44,45,46,47");
                assertThat(history(target, 40)).isEqualTo(clean.history());
                var verified = snapshot(target);
                assertThat(verified).isEqualTo(data);
                System.out.printf("DT30 %s source=%s V47=%s%n", lineage, digest(data), digest(verified));
                assertThat(scalar(target, """
                        SELECT count(*) FROM bookings b JOIN payments p ON p.booking_id=b.id
                        JOIN online_payment_completions l ON l.payment_id=p.id
                        JOIN payment_provider_events e ON e.event_id=l.applied_event_id
                        JOIN payment_provider_event_raw_evidence r ON r.event_id=e.event_id
                        JOIN payment_attempts a ON a.id=e.attempt_id AND a.payment_id=p.id
                        JOIN booking_status_history h ON h.booking_id=b.id AND h.transition_source='SYSTEM_COMPLETION'
                        JOIN booking_completion_attempts w ON w.booking_id=b.id AND w.attempt_count=3
                        JOIN field_slot_occupancies o ON o.id=b.occupancy_id AND o.released_at=b.completed_at
                        WHERE b.status='COMPLETED' AND p.status='PAID' AND p.method='VNPAY'
                          AND p.amount=b.gross_amount AND e.signature_verified AND e.effect_status='APPLIED'
                        """)).isEqualTo("1");
                assertThat(scalar(target, "SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NULL")).isEqualTo("1");
                assertThat(scalar(target, "SELECT count(*) FROM bookings WHERE temporal_snapshot_provenance='LEGACY_UNKNOWN' AND end_at IS NULL")).isEqualTo("1");
            }
            // Deliberately consume a new ID after the exact sequence comparison.
            try (var c = connect(dst, false)) {
                assertThat(scalar(c, "SELECT nextval('bookings_id_seq')")).isEqualTo("5");
                try (var s = c.createStatement()) {
                    assertThatThrownBy(() -> s.execute("UPDATE bookings SET gross_amount=1 WHERE id=1"))
                            .hasMessageContaining("immutable");
                }
            }
            readBack(dst);
            try (var source = connect(src, true)) {
                assertThat(seal(source)).isEqualTo(origin);
                assertThat(snapshot(source)).isEqualTo(data);
            }
            System.out.printf("DT30 %s -> canonical 42 -> 47, tables=%d sequences=%d history=%s "
                    + "shape/history rejection, rollback, dirty rejection, parity, next ID, restart, HTTP OK%n",
                    lineage, data.rows().size(), data.sequences().size(), origin.history());
        }
    }

    private static String digest(Snapshot snapshot) throws Exception {
        return hash(new java.util.TreeMap<>(snapshot.rows()).toString()
                + new java.util.TreeMap<>(snapshot.sequences()));
    }

    private static String versions(Connection c) throws SQLException {
        return scalar(c, "SELECT string_agg(version,',' ORDER BY installed_rank) FROM flyway_schema_history "
                + "WHERE version::int>=38 AND success");
    }

    private static void readBack(PostgreSQLContainer db) throws Exception {
        try (var app = SpringApplication.run(FootballBookingApiApplication.class,
                "--server.address=127.0.0.1", "--server.port=0", "--spring.profiles.active=test",
                "--spring.datasource.url=" + db.getJdbcUrl(), "--spring.datasource.username=" + db.getUsername(),
                "--spring.datasource.password=" + db.getPassword(), "--app.admin.email=a@fixture.test",
                "--app.auth.jwt-secret=synthetic-test-secret-only-for-this-local-fixture",
                "--app.booking.completion.delay-ms=3600000", "--app.payment.online-effect-retry-delay-ms=3600000",
                "--CORS_ALLOWED_ORIGINS=http://localhost:5173", "--VNPAY_CONTRACT_VERSION=2.1.0",
                "--VNPAY_TMN_CODE=TEST0001", "--VNPAY_HASH_SECRET=synthetic-test-signing-secret-only-for-this-fixture",
                "--VNPAY_PAYMENT_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "--VNPAY_RETURN_URL=https://fixture.test/api/payments/vnpay/return",
                "--VNPAY_IPN_URL=https://fixture.test/api/payments/vnpay/ipn",
                "--VNPAY_CURRENCY=VND", "--VNPAY_RESPONSE_SUCCESS_CODE=00",
                "--VNPAY_TRANSACTION_SUCCESS_CODE=00", "--VNPAY_ORDER_TYPE=other", "--VNPAY_LOCALE=vn",
                "--VNPAY_CHECKOUT_DURATION=15m")) {
            String api = "http://127.0.0.1:" + app.getEnvironment().getRequiredProperty("local.server.port") + "/api/";
            var json = new ObjectMapper();
            try (var http = HttpClient.newHttpClient()) {
                var login = HttpRequest.newBuilder(URI.create(api + "auth/login")).header("Content-Type","application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"email\":\"c@fixture.test\",\"password\":\"" + PASSWORD + "\"}")).build();
                var auth = http.send(login, HttpResponse.BodyHandlers.ofString());
                assertThat(auth.statusCode()).isEqualTo(200);
                String token = json.readTree(auth.body()).get("accessToken").asText();
                var request = HttpRequest.newBuilder(URI.create(api + "bookings/1"))
                        .header("Authorization","Bearer " + token).build();
                var result = http.send(request, HttpResponse.BodyHandlers.ofString());
                assertThat(result.statusCode()).as(result.body()).isEqualTo(200);
                var booking = json.readTree(result.body());
                assertThat(booking.path("bookingCode").asText()).isEqualTo("BK-2025-01-06");
                assertThat(booking.path("status").asText()).isEqualTo("COMPLETED");
                assertThat(booking.at("/paymentSummary/method").asText()).isEqualTo("VNPAY");
                assertThat(booking.at("/paymentSummary/status").asText()).isEqualTo("PAID");
                assertThat(booking.at("/cancellationPolicySnapshot/tiers").size()).isEqualTo(2);
            }
        }
    }
}
