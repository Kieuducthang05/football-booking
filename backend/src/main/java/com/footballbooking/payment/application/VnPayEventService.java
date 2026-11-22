package com.footballbooking.payment.application;

import java.util.Map;
import org.springframework.stereotype.Service;
import com.footballbooking.payment.api.VnPayIpnResponse;
import com.footballbooking.payment.api.VnPayReturnResponse;

/** Evidence commits before the separately proxied atomic business transaction. */
@Service
public class VnPayEventService {
    private final VnPayObservationService observations;
    private final OnlinePaymentEffectDispatcher dispatcher;

    public VnPayEventService(VnPayObservationService observations, OnlinePaymentEffectDispatcher dispatcher) {
        this.observations = observations;
        this.dispatcher = dispatcher;
    }

    public VnPayIpnResponse processIpn(Map<String, String> parameters) {
        var receipt = observations.recordIpn(parameters);
        // Exact duplicates must still retry an unapplied durable effect.
        var outcome = dispatcher.process(receipt.eventId());
        return switch (outcome) {
            case FAILED -> new VnPayIpnResponse("99", "Business effect not completed; retry required");
            case APPLIED -> new VnPayIpnResponse("00", "Payment and booking confirmed");
            case ALREADY_APPLIED -> new VnPayIpnResponse("02", "Payment and booking already confirmed");
            case NOT_APPLICABLE -> receipt.acknowledgment();
        };
    }

    public VnPayReturnResponse inspectBrowserReturn(Map<String, String> parameters) {
        return observations.inspectBrowserReturn(parameters);
    }
}
