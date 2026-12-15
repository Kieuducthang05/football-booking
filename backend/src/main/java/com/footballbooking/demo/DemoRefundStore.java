package com.footballbooking.demo;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.UUID;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
@Transactional(propagation=Propagation.MANDATORY)
public class DemoRefundStore {
    private final JdbcTemplate db;
    private final Clock clock;

    public DemoRefundStore(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    private record Paid(String method, BigDecimal amount) {}
    private record Intent(long id, String key, String method, BigDecimal amount, String status) {}
    public record Receipt(UUID eventId, long refundId, String method, BigDecimal amount, String currency,
            String outcome, UUID retryOf, Instant observedAt) {}
    private record Evidence(Receipt receipt, long actor, String key, String reference, boolean applied) {}
    public record State(long refundId, String intentKey, BigDecimal amount, String currency, String status,
            boolean dispatched, Integer jobFailures, List<Receipt> observations) {}

    // Internal, cumulative whole-VND entitlement computed by the calling business transaction.
    // No endpoint can create an intent, supply a target or select a payment to refund.
    public OptionalLong reserve(long bookingId, long paymentId, long target, String correlation) {
        if (target < 0 || correlation == null || correlation.isBlank() || correlation.length() > 96)
            throw conflict("REFUND_TARGET_INVALID");
        var paid = lockPaid(paymentId, bookingId, null);
        if (target > paid.amount.longValueExact()) throw conflict("REFUND_TARGET_INVALID");
        var existing = db.queryForList("""
            SELECT refund_id,target FROM demo_refund_intents WHERE payment_id=? AND correlation=?
            """, paymentId, correlation);
        if (!existing.isEmpty()) {
            var row = existing.getFirst();
            if (((BigDecimal)row.get("target")).longValueExact() != target) throw conflict("REFUND_KEY_CONFLICT");
            return OptionalLong.of((Long)row.get("refund_id"));
        }
        // Include legacy, failed, review, pending and acknowledged rows alike.
        long used = reservedOrRefunded(paymentId);
        if (target <= used) return OptionalLong.empty();
        long delta = target - used;
        var now = Timestamp.from(clock.instant());
        var key = paid.method + "-RF-" + UUID.randomUUID();
        var id = db.queryForObject("""
            INSERT INTO refunds(payment_id,original_paid_amount,amount,method,provider,status,attempt_reference,
                                reason,created_at,updated_at)
            VALUES(?,?,?,?,?,'REFUND_PENDING',?,'Demo refund',?,?) RETURNING id
            """, Long.class, paymentId, paid.amount, delta, paid.method, paid.method.equals("MOCK") ? "MOCK" : null,
                key, now, now);
        db.update("""
            INSERT INTO demo_refund_intents(refund_id,payment_id,booking_id,method,amount,target,intent_key,correlation,created_at)
            VALUES(?,?,?,?,?,?,?,?,?)
            """, id,paymentId,bookingId,paid.method,delta,target,key,correlation,now);
        if (paid.method.equals("MOCK")) enqueue(id, null);
        return OptionalLong.of(id);
    }

    public long previewUsed(long bookingId, long paymentId) {
        lockPaid(paymentId, bookingId, null);
        return reservedOrRefunded(paymentId);
    }

    private long reservedOrRefunded(long paymentId) {
        return db.queryForObject("SELECT coalesce(sum(amount),0) FROM refunds WHERE payment_id=?",
                BigDecimal.class, paymentId).longValueExact();
    }

    private Paid lockPaid(long paymentId, long bookingId, Long owner) {
        var owners = db.queryForList("""
            SELECT s.owner_id FROM bookings b JOIN fields f ON f.id=b.field_id JOIN stadiums s ON s.id=f.stadium_id
            WHERE b.id=? FOR UPDATE OF b
            """ + (owner == null ? "" : " FOR SHARE OF f,s"), Long.class, bookingId);
        if (owners.isEmpty() || owner != null && !owner.equals(owners.getFirst())) throw missing();
        var payments = db.query("""
            SELECT p.method,p.amount FROM payments p JOIN bookings b ON b.id=p.booking_id
            WHERE p.id=? AND b.id=? AND p.status='PAID' AND p.paid_at IS NOT NULL
              AND p.amount>0 AND p.amount=trunc(p.amount) AND p.amount=b.gross_amount
              AND b.snapshot_currency='VND' AND b.financial_snapshot_provenance='NATIVE'
              AND ((p.method='CASH' AND p.provider IS NULL AND p.provider_transaction_id IS NULL
                    AND b.occupancy_source_type='OFFLINE_BOOKING')
                OR (p.method='MOCK' AND p.provider='MOCK' AND b.occupancy_source_type='ONLINE_BOOKING'
                    AND EXISTS (SELECT FROM mock_payment_completions c WHERE c.payment_id=p.id
                        AND c.booking_id=b.id AND p.provider_transaction_id='MOCK-'||c.attempt_id)))
            FOR UPDATE OF p
            """, (rs,n) -> new Paid(rs.getString(1),rs.getBigDecimal(2)),paymentId,bookingId);
        if (payments.isEmpty()) throw conflict("REFUND_PAID_SOURCE_INVALID");
        return payments.getFirst();
    }

    private Intent lock(long id, Long owner) {
        var ids = db.queryForList("SELECT payment_id,booking_id FROM demo_refund_intents WHERE refund_id=?", id);
        if (ids.isEmpty()) throw missing();
        var row = ids.getFirst();
        var paid = lockPaid((Long)row.get("payment_id"), (Long)row.get("booking_id"), owner);
        var intents = db.query("""
            SELECT attempt_reference,method,amount,status FROM refunds
            WHERE id=? AND method=? AND (provider=method OR (method='CASH' AND provider IS NULL))
            FOR UPDATE
            """, (rs,n) -> new Intent(id,rs.getString(1),rs.getString(2),rs.getBigDecimal(3),rs.getString(4)),
            id,paid.method);
        if (intents.isEmpty()) throw conflict("REFUND_PAID_SOURCE_INVALID");
        return intents.getFirst();
    }

    private List<Evidence> history(Intent intent) {
        return db.query("""
            SELECT e.*,a.applied_at FROM demo_refund_events e LEFT JOIN demo_refund_applications a USING(event_id)
            WHERE refund_id=? ORDER BY seq
            """, (rs,n) -> new Evidence(new Receipt(rs.getObject("event_id",UUID.class),intent.id,intent.method,
                intent.amount,"VND",rs.getString("outcome"),rs.getObject("retry_of",UUID.class),
                rs.getTimestamp("observed_at").toInstant()),rs.getLong("actor_id"),rs.getString("command_key"),
                rs.getString("cash_reference"),rs.getTimestamp("applied_at") != null),intent.id);
    }

    private boolean dispatched(long id) {
        return db.queryForObject("SELECT EXISTS(SELECT FROM demo_refund_dispatches WHERE refund_id=?)", Boolean.class,id);
    }

    public State state(long id) {
        var intent = lock(id,null);
        if (!intent.method.equals("MOCK")) throw conflict("REFUND_METHOD_INVALID");
        var jobs = db.queryForList("SELECT failures FROM demo_refund_jobs WHERE refund_id=?",Integer.class,id);
        return new State(id,intent.key,intent.amount,"VND",intent.status,dispatched(id),
                jobs.isEmpty() ? null : jobs.getFirst(), history(intent).stream().map(Evidence::receipt).toList());
    }

    public Receipt observe(long id, long admin, DemoRefundController.Observation command) {
        return record(lock(id,null),admin,command.commandKey(),command.outcome().name(),command.retryOf(),null);
    }

    public Receipt acknowledge(long id, long owner, DemoRefundController.CashAck command) {
        return record(lock(id,owner),owner,command.commandKey(),"CASH_ACK",null,command.reference());
    }

    private Receipt record(Intent intent, long actor, String key, String outcome, UUID retryOf, String reference) {
        boolean cash = reference != null;
        if (!intent.method.equals(cash ? "CASH" : "MOCK")) throw conflict("REFUND_METHOD_INVALID");
        var prior = history(intent);
        for (var e : prior) {
            if (!e.key.equals(key)) continue;
            if (e.actor != actor || !e.receipt.outcome.equals(outcome) || !Objects.equals(e.receipt.retryOf,retryOf)
                    || !Objects.equals(e.reference,reference)) throw conflict("REFUND_KEY_CONFLICT");
            return e.receipt;
        }
        if (intent.status.equals("REFUNDED")) throw conflict("REFUND_FINAL");
        if (!cash && !dispatched(intent.id)) throw conflict("REFUND_AWAITING_DISPATCH");
        if (prior.isEmpty()) {
            if (retryOf != null || !intent.status.equals("REFUND_PENDING")) throw conflict("REFUND_RETRY_INVALID");
        } else {
            var last = prior.getLast();
            if (cash || !last.applied || !last.receipt.eventId.equals(retryOf)
                    || !List.of("REFUND_FAILED","NEEDS_REVIEW").contains(intent.status))
                throw conflict("REFUND_RETRY_INVALID");
        }
        var event = UUID.randomUUID();
        var observed = db.queryForObject("""
            INSERT INTO demo_refund_events(event_id,refund_id,method,actor_id,command_key,outcome,cash_reference,retry_of,observed_at)
            VALUES(?,?,?,?,?,?,?,?,?) RETURNING observed_at
            """,Timestamp.class,event,intent.id,intent.method,actor,key,outcome,reference,retryOf,Timestamp.from(clock.instant()));
        var receipt = new Receipt(event,intent.id,intent.method,intent.amount,"VND",outcome,retryOf,observed.toInstant());
        if (cash) apply(intent,receipt);
        else enqueue(intent.id,event);
        return receipt;
    }

    private void enqueue(long id, UUID event) {
        db.update("INSERT INTO demo_refund_jobs(refund_id,event_id,due_at) VALUES(?,?,?)",
                id,event,Timestamp.from(clock.instant()));
    }

    // Re-read under locks. A stale scan must never consume a newer job for the same refund.
    public boolean execute(long id, UUID event) {
        var intent = lock(id,null);
        if (!intent.method.equals("MOCK")) throw conflict("REFUND_METHOD_INVALID");
        if (db.update("""
            DELETE FROM demo_refund_jobs WHERE refund_id=? AND event_id IS NOT DISTINCT FROM ?
              AND failures<5 AND due_at<=?
            """,id,event,Timestamp.from(clock.instant())) == 0) return false;
        if (event == null) {
            db.update("INSERT INTO demo_refund_dispatches(refund_id,dispatched_at) VALUES(?,?)",
                    id,Timestamp.from(clock.instant()));
        } else {
            var last = history(intent).getLast();
            if (last.applied || !last.receipt.eventId.equals(event)) throw conflict("REFUND_RETRY_INVALID");
            apply(intent,last.receipt);
        }
        return true;
    }

    private void apply(Intent intent, Receipt receipt) {
        var now = Timestamp.from(clock.instant());
        db.update("INSERT INTO demo_refund_applications(event_id,applied_at) VALUES(?,?)",receipt.eventId,now);
        String status = switch (receipt.outcome) {
            case "ACK_SUCCESS", "CASH_ACK" -> "REFUNDED";
            case "FAILURE" -> "REFUND_FAILED";
            case "TIMEOUT" -> "NEEDS_REVIEW";
            default -> throw conflict("REFUND_OUTCOME_INVALID");
        };
        boolean ack = status.equals("REFUNDED");
        db.update("""
            UPDATE refunds SET status=?,provider_reference=?,evidence_reference=?,acknowledged_at=?,
                failure_reason=?,review_reason=?,updated_at=?,version=version+1 WHERE id=?
            """,status,ack && intent.method.equals("MOCK") ? intent.key : null,
            ack ? intent.method+"-ACK-"+receipt.eventId : null,ack ? Timestamp.from(receipt.observedAt) : null,
            status.equals("REFUND_FAILED") ? "MOCK_FAILURE" : null,
            status.equals("NEEDS_REVIEW") ? "MOCK_TIMEOUT" : null,now,intent.id);
    }

    private BusinessException conflict(String code) {
        return new BusinessException(code,code,HttpStatus.CONFLICT);
    }

    private ResourceNotFoundException missing() {
        return new ResourceNotFoundException("Refund not found");
    }
}
