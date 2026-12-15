package com.footballbooking.demo;

import com.footballbooking.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DefaultMockIsolationTests extends PostgresIntegrationTest {
    @Autowired MockMvc http;
    @Test @WithMockUser(username="4",roles="ADMIN")
    void noRefundWorkerOrObservationRoute() throws Exception {
        http.perform(post("/api/demo/jobs/expiry/run")).andExpect(status().isNotFound());
        http.perform(post("/api/demo/jobs/refund/run")).andExpect(status().isNotFound());
        http.perform(post("/api/demo/refunds/1/observations")).andExpect(status().isNotFound());
        http.perform(get("/api/demo/refunds/1")).andExpect(status().isNotFound());
    }
    @Test @WithMockUser(username="1",roles="OWNER")
    void noDemoCashAck() throws Exception {
        http.perform(patch("/api/owner/bookings/1/cancel")).andExpect(status().isNotFound());
        http.perform(get("/api/owner/bookings/1/cancellation-preview")).andExpect(status().isNotFound());
        http.perform(post("/api/owner/refunds/1/acknowledge-cash")).andExpect(status().isNotFound());
    }
    @Test @WithMockUser(username="2",roles="CUSTOMER")
    void defaultHasNoMockRouteOrCapability() throws Exception {
        http.perform(get("/api/bookings/1/cancellation-preview")).andExpect(status().isNotFound());
        http.perform(get("/api/capabilities")).andExpect(jsonPath("$.bookingCancellation").value(false));
        http.perform(get("/api/capabilities")).andExpect(status().isOk()).andExpect(jsonPath("$.mockObservations").value(false)).andExpect(jsonPath("$.mockRefunds").value(false)).andExpect(jsonPath("$.cashRefundAcknowledgement").value(false)).andExpect(jsonPath("$.mockCheckout").value(false)).andExpect(jsonPath("$.paymentMode").value("VNPAY"));
        http.perform(post("/api/demo/bookings/1/checkout").contentType("application/json").content("{}")).andExpect(status().isNotFound());
        http.perform(post("/api/demo/payments/1/observations").contentType("application/json").content("{\"outcome\":\"SUCCESS\",\"commandKey\":\"command_001\"}")).andExpect(status().isNotFound());
        http.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("/api/demo/payments/"))));
    }
}
