package com.footballbooking.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.footballbooking.common.exception.*;
import com.footballbooking.config.security.CurrentUserProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
@RequestMapping("/api/demo/payments/{paymentId}/observations")
@PreAuthorize("hasRole('CUSTOMER')")
public class MockObservationController {
    private final JdbcTemplate db;
    private final CurrentUserProvider users;
    private final Clock clock;
    public MockObservationController(JdbcTemplate db, CurrentUserProvider users, Clock clock) {
        this.db=db; this.users=users; this.clock=clock;
    }
    public enum Outcome { SUCCESS, FAILURE, TIMEOUT }
    public record Command(@NotNull Outcome outcome,
            @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,96}") String commandKey, UUID retryOf) {
        @JsonAnySetter public void rejectUnknown(String name, Object value) {
            throw new IllegalArgumentException("Unknown mock observation field: " + name);
        }
    }
    public record Observation(UUID attemptId, UUID eventId, long paymentId, long bookingId,
            BigDecimal amount, String currency, String provenance, Outcome outcome, UUID retryOf,
            String commandKey, String effectStatus, Instant observedAt) {}

    @GetMapping
    @Transactional(readOnly=true)
    @Operation(summary="Read durable MOCK observations owned by the customer")
    public List<Observation> list(@PathVariable long paymentId) {
        own(paymentId, false);
        return observations(paymentId);
    }

    @PostMapping
    @Transactional
    @Operation(summary="Persist a MOCK observation only; never marks paid or confirms a booking",
        description="400 invalid/unknown payload; 401 unauthenticated; 403 wrong role; 404 foreign object; 409 non-MOCK, finalized, expired, conflicting key or unresolved attempt. Same key+payload replays identity. New attempt requires FAILURE and retryOf. TIMEOUT/SUCCESS block a new charge. No automatic retry or provider I/O.")
    public Observation observe(@PathVariable long paymentId, @Valid @RequestBody Command command) {
        var payment = own(paymentId, true);
        var prior = observations(paymentId);
        for (var o : prior) if (o.commandKey().equals(command.commandKey())) {
            if (o.outcome()!=command.outcome() || !Objects.equals(o.retryOf(), command.retryOf()))
                throw conflict("MOCK_COMMAND_CONFLICT");
            return o;
        }
        if (!"MOCK".equals(payment.get("method")) || !"MOCK".equals(payment.get("provider")))
            throw conflict("MOCK_PAYMENT_REQUIRED");
        if (!"PENDING".equals(payment.get("status")) || !"PENDING_PAYMENT".equals(payment.get("booking_status"))
                || payment.get("expires_at")==null
                || !clock.instant().isBefore(((java.sql.Timestamp)payment.get("expires_at")).toInstant()))
            throw conflict("MOCK_PAYMENT_NOT_OPEN");
        if (prior.isEmpty()) {
            if (command.retryOf()!=null) throw conflict("MOCK_RETRY_INVALID");
        } else {
            // The unique retry_of constraint also prevents branching the retry chain.
            var last = prior.getLast();
            if (last.outcome()!=Outcome.FAILURE) throw conflict("MOCK_ATTEMPT_UNRESOLVED");
            if (!last.attemptId().equals(command.retryOf())) throw conflict("MOCK_RETRY_INVALID");
        }
        var attempt=UUID.randomUUID(); var event=UUID.randomUUID(); var now=clock.instant();
        db.update("INSERT INTO mock_payment_attempts(attempt_id,payment_id,booking_id,amount,customer_id,command_key,retry_of,created_at) VALUES (?,?,?,?,?,?,?,?)",
                attempt,paymentId,payment.get("booking_id"),payment.get("amount"),users.requireUserId(),command.commandKey(),command.retryOf(),java.sql.Timestamp.from(now));
        db.update("INSERT INTO mock_payment_events(event_id,attempt_id,payment_id,outcome,observed_at) VALUES (?,?,?,?,?)",
                event,attempt,paymentId,command.outcome().name(),java.sql.Timestamp.from(now));
        return observations(paymentId).stream().filter(o -> o.attemptId().equals(attempt)).findFirst().orElseThrow();
    }
    private Map<String,Object> own(long id, boolean lock) {
        if (lock && db.queryForList("SELECT b.id FROM bookings b WHERE b.id=(SELECT booking_id FROM payments WHERE id=?) AND b.customer_id=? FOR UPDATE",id,users.requireUserId()).isEmpty())
            throw new ResourceNotFoundException("Payment not found");
        var rows=db.queryForList("SELECT p.*, b.status AS booking_status,b.expires_at FROM payments p JOIN bookings b ON b.id=p.booking_id WHERE p.id=? AND b.customer_id=?" + (lock ? " FOR UPDATE OF p" : ""),id,users.requireUserId());
        if(rows.isEmpty()) throw new ResourceNotFoundException("Payment not found");
        return rows.getFirst();
    }
    private List<Observation> observations(long id) {
        return db.query("SELECT a.*,e.event_id,e.outcome,e.effect_status,e.observed_at FROM mock_payment_attempts a JOIN mock_payment_events e USING(attempt_id,payment_id) WHERE a.payment_id=? ORDER BY a.sequence_number",
            (rs,n) -> new Observation(rs.getObject("attempt_id",UUID.class),rs.getObject("event_id",UUID.class),id,rs.getLong("booking_id"),rs.getBigDecimal("amount"),rs.getString("currency"),"MOCK",Outcome.valueOf(rs.getString("outcome")),rs.getObject("retry_of",UUID.class),rs.getString("command_key"),rs.getString("effect_status"),rs.getTimestamp("observed_at").toInstant()),id);
    }
    private BusinessException conflict(String code) { return new BusinessException(code,code,HttpStatus.CONFLICT); }
}
