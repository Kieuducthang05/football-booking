package com.footballbooking.common.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import com.footballbooking.common.logging.RequestIdFilter;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class GlobalExceptionLoggingTests {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void serverErrorsKeepCorrelationWithoutLoggingExceptionData(boolean databaseError) {
        var request = new MockHttpServletRequest("POST", "/api/example");
        request.setAttribute(RequestIdFilter.REQUEST_ATTRIBUTE, "safe-request-42");
        String privateValue = "private-password-and-email@example.test";
        var cause = new IllegalStateException("nested " + privateValue);
        Exception failure = databaseError
                ? new DataIntegrityViolationException("SQL detail " + privateValue, cause)
                : new IllegalStateException("request detail " + privateValue, cause);
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        var captured = new ListAppender<ILoggingEvent>();
        captured.start();
        logger.addAppender(captured);
        try {
            var handler = new GlobalExceptionHandler();
            var response = databaseError
                    ? handler.handleDataIntegrityViolation((DataIntegrityViolationException) failure, request)
                    : handler.handleUnexpected(failure, request);
            assertThat(response.getStatusCode().value()).isEqualTo(500);
            assertThat(captured.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.ERROR);
                assertThat(event.getFormattedMessage())
                        .contains("safe-request-42", failure.getClass().getSimpleName())
                        .doesNotContain(privateValue, "nested", "SQL detail", "request detail");
                assertThat(event.getThrowableProxy()).isNull();
                assertThat(event.getArgumentArray())
                        .containsExactly(failure.getClass().getSimpleName(), "safe-request-42");
            });
        } finally {
            logger.detachAppender(captured);
            captured.stop();
        }
    }
}
