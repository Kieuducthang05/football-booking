package com.footballbooking.demo;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;

import org.slf4j.LoggerFactory;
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
public class DemoRefundWorker {
    private final JdbcTemplate db;
    private final DemoRefundStore store;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public DemoRefundWorker(JdbcTemplate db, DemoRefundStore store, Clock clock, PlatformTransactionManager manager) {
        this.db = db;
        this.store = store;
        this.clock = clock;
        transaction = new TransactionTemplate(manager);
        transaction.setTimeout(5);
    }

    private record Job(long id, UUID event, int failures) {}
    public record Batch(int processed, int failed) {}

    @Scheduled(fixedDelayString="${app.payment.mock.refund-delay-ms:5000}",
               initialDelayString="${app.payment.mock.refund-delay-ms:5000}")
    @Transactional(propagation=Propagation.NEVER)
    public Batch run() {
        var jobs = db.query("""
            SELECT refund_id,event_id,failures FROM demo_refund_jobs
            WHERE failures<5 AND due_at<=? ORDER BY due_at,refund_id LIMIT 20
            """, (rs,n) -> new Job(rs.getLong(1),rs.getObject(2,UUID.class),rs.getInt(3)),Timestamp.from(clock.instant()));
        int processed = 0;
        int failed = 0;
        for (var job : jobs) {
            try {
                if (Boolean.TRUE.equals(transaction.execute(tx -> {
                    db.execute("SET LOCAL lock_timeout='1s'");
                    return store.execute(job.id,job.event);
                }))) processed++;
            } catch (RuntimeException error) {
                // Back off only the failed generation. No business locks in this separate autocommit.
                db.update("""
                    UPDATE demo_refund_jobs SET failures=failures+1,due_at=?
                    WHERE refund_id=? AND event_id IS NOT DISTINCT FROM ? AND failures=?
                    """,Timestamp.from(clock.instant().plusSeconds(5L << job.failures)),job.id,job.event,job.failures);
                LoggerFactory.getLogger(getClass()).warn("Refund job {} rolled back ({})",job.id,error.getClass().getSimpleName());
                failed++;
            }
        }
        return new Batch(processed,failed);
    }
}
