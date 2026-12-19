package com.footballbooking.pricing;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.footballbooking.pricing.api.OwnerFieldSlotController;
import com.footballbooking.pricing.api.OwnerOperatingHoursController;
import com.footballbooking.pricing.application.FieldSlotPlanService;
import com.footballbooking.pricing.application.OperatingHoursService;

class PricingRequestValidationTests {
	private final FieldSlotPlanService plans = mock(FieldSlotPlanService.class);
	private final OperatingHoursService hours = mock(OperatingHoursService.class);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
			new OwnerFieldSlotController(plans), new OwnerOperatingHoursController(hours)).build();
	private static final String BASE = "/api/owner/fields/7/slot-plans";
	private static final String PLAN = """
			{"name":"Schedule","durationMinutes":60,"breakMinutes":0,
			 "windowStartTime":"08:00:00","windowEndTime":"10:00:00",
			 "effectiveFrom":"2027-01-01","days":["MONDAY"],
			 "slots":[{"startTime":"08:00:00","priceAmount":100000,"bookable":true,"displayOrder":0}],
			 "version":0}
			""";

	@ParameterizedTest
	@ValueSource(strings = {"createDays", "updateDays", "createSlots", "updateSlots", "copyDays", "hours"})
	void rejectsNullCollectionElementsBeforeCallingService(String scenario) throws Exception {
		MockHttpServletRequestBuilder request;
		String body;
		if (scenario.equals("hours")) {
			request = put("/api/owner/stadiums/7/operating-hours");
			body = "{\"hours\":[null,null,null,null,null,null,null]}";
		}
		else if (scenario.equals("copyDays")) {
			request = post(BASE + "/9/copy");
			body = "{\"targetFieldId\":8,\"name\":\"Copy\",\"effectiveFrom\":\"2027-01-01\",\"days\":[null]}";
		}
		else {
			request = scenario.startsWith("create") ? post(BASE) : put(BASE + "/9");
			body = scenario.endsWith("Days")
					? PLAN.replace("[\"MONDAY\"]", "[null]")
					: PLAN.replace("[{\"startTime\":\"08:00:00\",\"priceAmount\":100000,\"bookable\":true,\"displayOrder\":0}]", "[null]");
		}
		mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(plans, hours);
	}

	@Test
	void validPlanStillReachesService() throws Exception {
		mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(PLAN))
				.andExpect(status().isCreated());
		verify(plans).create(eq(7L), any());
	}

	@Test
	void omittedCopyDaysStillUsesTheExistingSchedule() throws Exception {
		mvc.perform(post(BASE + "/9/copy").contentType(MediaType.APPLICATION_JSON)
				.content("{\"targetFieldId\":8,\"name\":\"Copy\",\"effectiveFrom\":\"2027-01-01\"}"))
				.andExpect(status().isCreated());
		verify(plans).copy(eq(7L), eq(9L), argThat(request -> request.days() == null));
	}
}
