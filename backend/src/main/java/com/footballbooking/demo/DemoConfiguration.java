package com.footballbooking.demo;

import java.time.Duration;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.context.annotation.*;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.jdbc.core.JdbcTemplate;
import com.footballbooking.payment.application.*;
import com.footballbooking.payment.domain.*;
import com.footballbooking.auth.application.PasswordResetMailSender;

@Configuration
@Profile("demo")
public class DemoConfiguration {
    @Bean
    FlywayMigrationStrategy demoMigrationStrategy(DataSource dataSource) {
        return flyway -> {
            var db = new JdbcTemplate(dataSource);
            if (!db.queryForObject("SELECT current_database() ~ '^football_booking_demo_[a-z0-9_]+$' AND current_user = 'football_booking_demo'", Boolean.class)
                    || db.queryForObject("SELECT count(*) FROM public.booking_demo_environment", Integer.class) != 1
                    || !"DEMO".equals(db.queryForObject("SELECT environment FROM public.booking_demo_environment", String.class)))
                throw new IllegalStateException("Dedicated DEMO database marker missing");
            if (db.queryForObject("SELECT to_regclass('public.flyway_schema_history') IS NULL", Boolean.class)
                    && db.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name <> 'booking_demo_environment'", Integer.class) != 0)
                throw new IllegalStateException("Demo baseline requires a pristine marker-only database");
            flyway.migrate();
        };
    }

    @Bean
    PasswordResetMailSender demoMailSender() {
        // Do not log reset codes or send mail outside the demo environment.
        return (recipient, name, code, ttl) -> {};
    }

    @Bean
    PaymentGateway disabledRealGateway() {
        // Dependency for existing readers. No checkout, signing, merchant identity or provider observation in demo.
        return new PaymentGateway() {
            private IllegalStateException disabled() { return new IllegalStateException("Real provider access is disabled in demo"); }
            public PaymentProvider provider() { return PaymentProvider.MOCK; }
            public GatewayCheckout createCheckout(PaymentAttempt attempt) { throw disabled(); }
            public GatewayObservation inspectObservation(Map<String,String> parameters) { throw disabled(); }
            public String redactRawEvidence(Map<String,String> parameters) { throw disabled(); }
            public String rawEvidenceHash(Map<String,String> parameters) { throw disabled(); }
            public String merchantAccountFingerprint() { throw disabled(); }
            public Duration checkoutDuration() { throw disabled(); }
            public Duration rawEvidenceRetention() { return Duration.ofDays(180); }
        };
    }
}
