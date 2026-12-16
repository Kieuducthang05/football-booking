package com.footballbooking.demo;

import org.junit.jupiter.api.Test;
import com.footballbooking.booking.application.MockCheckoutController;
import com.footballbooking.booking.application.MockPaymentService;
import com.footballbooking.booking.application.DemoCancellationController;
import com.footballbooking.booking.application.DemoCancellationService;
import com.footballbooking.booking.application.DemoExpiry;
import com.footballbooking.booking.application.DemoExpiryWorker;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class DemoIsolationTests {
    private static final Class<?>[] MOCK_BEANS = {
        MockObservationController.class, MockCheckoutController.class, MockObservationStore.class,
        DemoRefundController.class, DemoRefundStore.class, DemoRefundWorker.class, MockPaymentService.class,
        DemoCancellationController.class, DemoCancellationService.class, DemoExpiry.class, DemoExpiryWorker.class
    };

    @Test void noObservationBeanUnlessBothProfileAndFlagArePresent() {
        for (String profile : new String[]{"", "local", "staging", "prod", "production", "demo"}) {
            var base = new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withUserConfiguration(MOCK_BEANS)
                    .withPropertyValues("DB_URL=jdbc:postgresql://127.0.0.1:5544/fixture",
                            "DB_USERNAME=fixture", "DB_PASSWORD=fixture", "DEMO_DB_PASSWORD=fixture");
            if (!profile.isEmpty()) base = base.withPropertyValues("spring.profiles.active=" + profile);
            base.withUserConfiguration(DemoSafetyConfiguration.class).run(c -> {
                assertThat(c).hasNotFailed();
                var env = c.getEnvironment();
                if (profile.isEmpty()) assertThat(env.getDefaultProfiles()).containsExactly("local");
                else assertThat(env.getActiveProfiles()).containsExactly(profile);
                assertThat(env.getProperty("app.payment.mock.enabled", Boolean.class, false)).isFalse();
                for (Class<?> bean : MOCK_BEANS) assertThat(c).doesNotHaveBean(bean);
            });
            if (!profile.equals("demo")) {
                // Check registration independently of the early startup veto.
                base.withPropertyValues("app.payment.mock.enabled=true").run(c -> {
                    assertThat(c).hasNotFailed();
                    for (Class<?> bean : MOCK_BEANS) assertThat(c).doesNotHaveBean(bean);
                });
            }
        }
    }
    private ApplicationContextRunner runner(String profiles, boolean flag) {
        return new ApplicationContextRunner().withUserConfiguration(DemoSafetyConfiguration.class)
            .withPropertyValues("spring.profiles.active="+profiles,"app.payment.mock.enabled="+flag,
                "spring.datasource.url=jdbc:postgresql://localhost:5544/football_booking_demo_test",
                "spring.datasource.username=football_booking_demo");
    }
    @Test void flagFailsOutsideDemoAndMixedProfilesFailEvenWithoutFlag() {
        for(String p : new String[]{"", "local", "staging", "production", "prod", "test"})
            runner(p,true).run(c -> assertThat(c).hasFailed());
        for(String p : new String[]{"demo,production","demo,prod","demo,staging","local,demo"})
            for(boolean flag : new boolean[]{true,false}) runner(p,flag).run(c -> assertThat(c).hasFailed());
    }
    @Test void defaultOffAndExplicitDemoOptIn() {
        for(String profile: new String[]{"","local","staging","prod","production"})
            runner(profile,false).run(c -> assertThat(c).hasNotFailed());
        runner("demo",false).run(c -> assertThat(c).hasNotFailed());
        runner("demo",true).run(c -> assertThat(c).hasNotFailed());
    }
    @Test void refusesRemoteOrdinaryDbSharedUserAndUrlOptions() {
        for(String url : new String[]{"jdbc:postgresql://prod.example:5432/football_booking_demo_test",
            "jdbc:postgresql://localhost:5432/football_booking", "jdbc:postgresql://localhost:5544/football_booking_demo_test?currentSchema=production"})
            runner("demo",true).withPropertyValues("spring.datasource.url="+url).run(c -> assertThat(c).hasFailed());
        runner("demo",true).withPropertyValues("spring.datasource.username=production_app").run(c -> assertThat(c).hasFailed());
    }
}
