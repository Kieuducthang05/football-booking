package com.footballbooking.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class DatabaseErrorLoggingTests {
    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "prod"})
    void profilesSuppressDatabaseErrorsContainingPrivateRowValues(String profile) throws Exception {
        var environment = new StandardEnvironment();
        var loader = new YamlPropertySourceLoader();
        environment.getPropertySources().addLast(loader.load("base",
                new ClassPathResource("application.yaml")).getFirst());
        environment.getPropertySources().addFirst(loader.load(profile,
                new ClassPathResource("application-" + profile + ".yaml")).getFirst());
        var context = new LoggerContext();
        try {
            var events = new ListAppender<ILoggingEvent>();
            events.setContext(context);
            events.start();
            for (String name : new String[] {
                    "org.hibernate.orm.jdbc.error",
                    "org.hibernate.engine.jdbc.spi.SqlExceptionHelper"}) {
                String configured = environment.getRequiredProperty("logging.level." + name);
                assertThat(configured).isEqualTo("OFF");
                var logger = context.getLogger(name);
                logger.setLevel(Level.valueOf(configured));
                logger.addAppender(events);
                logger.error("Key (email)=(private@example.test) already exists",
                        new IllegalStateException("private SQL parameters"));
            }
            assertThat(events.list).isEmpty();
            events.stop();
        } finally {
            context.stop();
        }
    }
}
