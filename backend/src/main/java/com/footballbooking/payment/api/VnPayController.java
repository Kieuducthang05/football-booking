package com.footballbooking.payment.api;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.payment.application.VnPayEventService;

@RestController
@RequestMapping("/api/payments/vnpay")
@org.springframework.context.annotation.Profile("!demo")
public class VnPayController {

	private final VnPayEventService eventService;

	public VnPayController(VnPayEventService eventService) {
		this.eventService = eventService;
	}

	@GetMapping("/ipn")
	@ResponseStatus(HttpStatus.OK)
	public VnPayIpnResponse ipn(@RequestParam MultiValueMap<String, String> parameters) {
		return eventService.processIpn(flattenWithoutTrustingAmbiguousValues(parameters));
	}

	@GetMapping("/return")
	@ResponseStatus(HttpStatus.OK)
	public VnPayReturnResponse browserReturn(@RequestParam MultiValueMap<String, String> parameters) {
		return eventService.inspectBrowserReturn(flattenWithoutTrustingAmbiguousValues(parameters));
	}

	private Map<String, String> flattenWithoutTrustingAmbiguousValues(
			MultiValueMap<String, String> parameters) {
		Map<String, String> result = new LinkedHashMap<>();
		parameters.forEach((key, values) -> {
			// A duplicate provider field is ambiguous and cannot verify against a
			// single canonical payload. Joining preserves bounded forensic evidence
			// and deterministically makes signature verification fail closed.
			result.put(key, values == null ? "" : String.join("\u001f", values));
		});
		return result;
	}
}
