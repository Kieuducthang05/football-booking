package com.footballbooking.demo;

import org.junit.jupiter.api.Test;
import com.footballbooking.booking.application.MockCheckoutController;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class DemoIsolationTests {
    @Test void noObservationBeanUnlessBothProfileAndFlagArePresent() {
        for(String profile: new String[]{"local","demo"}) for(boolean flag:new boolean[]{false,true}) {
            if(profile.equals("demo") && flag) continue;
            new ApplicationContextRunner().withUserConfiguration(MockObservationController.class, MockCheckoutController.class, MockObservationStore.class,
                    DemoRefundController.class, DemoRefundStore.class, DemoRefundWorker.class)
                .withPropertyValues("spring.profiles.active="+profile,"app.payment.mock.enabled="+flag)
                .run(c -> assertThat(c).doesNotHaveBean(MockObservationController.class)
                    .doesNotHaveBean(MockCheckoutController.class).doesNotHaveBean(MockObservationStore.class)
                    .doesNotHaveBean(DemoRefundController.class).doesNotHaveBean(DemoRefundStore.class)
                    .doesNotHaveBean(DemoRefundWorker.class));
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
        runner("",false).run(c -> assertThat(c).hasNotFailed());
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
