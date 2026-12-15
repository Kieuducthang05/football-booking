package com.footballbooking.demo;

import java.util.Arrays;
import org.springframework.core.env.Environment;

/** Evaluated before datasource creation, including when the flag is accidentally enabled elsewhere. */
public final class DemoIsolation {
    private DemoIsolation() {}

    public static void validate(Environment env) {
        var profiles = Arrays.asList(env.getActiveProfiles());
        boolean demo = profiles.contains("demo");
        boolean enabled = env.getProperty("app.payment.mock.enabled", Boolean.class, false);
        if (enabled && !demo) throw new IllegalStateException("Mock payments require the demo profile");
        if (!demo) return;
        if (profiles.stream().anyMatch(p -> !p.equals("demo") && !p.equals("test")))
            throw new IllegalStateException("Demo cannot be mixed with other deployment profiles");
        String url = env.getProperty("spring.datasource.url", "");
        if (!url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1|postgres-demo):[0-9]+/football_booking_demo_[a-z0-9_]+"))
            throw new IllegalStateException("Demo requires a dedicated local football_booking_demo_* database without URL options");
        if (!"football_booking_demo".equals(env.getProperty("spring.datasource.username")))
            throw new IllegalStateException("Demo requires the dedicated football_booking_demo database role");
    }
}
