package com.footballbooking.booking.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.temporal.ChronoUnit;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
public class DemoExpiryWorker {
    private final JdbcTemplate db;
    private final DemoExpiry expiry;
    private final Clock clock;
    private final MeterRegistry meters;
    private final TransactionTemplate tx;
    private final int limit;

    public DemoExpiryWorker(JdbcTemplate db, DemoExpiry expiry, Clock clock, MeterRegistry meters,
            PlatformTransactionManager manager, @Value("${app.booking.expiry.batch-size:20}") int limit) {
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("Expiry batch size must be 1..100");
        this.db = db;
        this.expiry = expiry;
        this.clock = clock;
        this.meters = meters;
        this.limit = limit;
        tx = new TransactionTemplate(manager);
        tx.setTimeout(10);
    }

    private record Candidate(long id, int failures) {}
    public record Batch(int expired, int skipped, int failed) {}

    @Scheduled(fixedDelayString="${app.booking.expiry.delay-ms:30000}",
               initialDelayString="${app.booking.expiry.delay-ms:30000}")
    @Transactional(propagation=Propagation.NEVER)
    public Batch run() {
        var now = Timestamp.from(clock.instant().truncatedTo(ChronoUnit.MICROS));
        var candidates = db.query("""
            SELECT b.id,coalesce(r.failures,0) FROM bookings b
            LEFT JOIN booking_expiry_retries r ON r.booking_id=b.id
            WHERE b.status='PENDING_PAYMENT' AND b.occupancy_source_type='ONLINE_BOOKING'
              AND b.expires_at<=? AND (r.booking_id IS NULL OR (r.failures<5 AND r.due_at<=?))
              AND NOT EXISTS (SELECT FROM payments p WHERE p.booking_id=b.id
                  AND (p.status='PAID' OR p.method<>'MOCK' OR p.provider IS DISTINCT FROM 'MOCK'))
            ORDER BY b.expires_at,b.id LIMIT ?
            """, (rs,n) -> new Candidate(rs.getLong(1),rs.getInt(2)), now,now,limit);
        int expired = 0, failed = 0;
        for (var item : candidates) {
            try {
                boolean changed = Boolean.TRUE.equals(tx.execute(status -> expiry.expire(item.id,item.failures)));
                if (changed) expired++;
                count(changed ? "expired" : "skipped");
            } catch (RuntimeException error) {
                failed++;
                count("failed");
                LoggerFactory.getLogger(getClass()).warn("Expiry rolled back bookingId={} error={}",
                        item.id, error.getClass().getSimpleName());
                try {
                    // Separate transaction after rollback. Concurrent failures of the same generation count once.
                    tx.executeWithoutResult(status -> {
                        db.execute("SET LOCAL lock_timeout='1s'");
                        db.update("""
                            INSERT INTO booking_expiry_retries(booking_id,failures,due_at)
                            SELECT id,?,? FROM bookings WHERE id=? AND status='PENDING_PAYMENT'
                            ON CONFLICT(booking_id) DO UPDATE SET failures=excluded.failures,due_at=excluded.due_at
                            WHERE booking_expiry_retries.failures=?
                            """, item.failures+1, Timestamp.from(clock.instant().plusSeconds(5L << item.failures)),
                                item.id,item.failures);
                    });
                } catch (RuntimeException metadataFailure) {
                    count("metadata_failure");
                }
            }
        }
        return new Batch(expired,candidates.size()-expired-failed,failed);
    }

    private void count(String outcome) {
        meters.counter("booking.expiry.attempts","outcome",outcome).increment();
    }
}
